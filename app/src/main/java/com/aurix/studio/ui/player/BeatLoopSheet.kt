package com.aurix.studio.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.aurix.studio.R
import com.aurix.studio.data.model.Song
import com.aurix.studio.playback.BeatLoop
import com.aurix.studio.playback.SongLoop
import com.aurix.studio.tr
import com.aurix.studio.ui.components.ActionHeader
import com.aurix.studio.ui.components.ActionSheet
import com.aurix.studio.ui.components.PrismButton
import com.aurix.studio.ui.components.PrismChip
import com.aurix.studio.ui.components.PrismOutlinedButton
import com.aurix.studio.ui.theme.LocalContainer
import kotlinx.coroutines.launch

private fun clock(ms: Double) = (ms / 1000).toInt().let { "%d:%02d".format(it / 60, it % 60) }

/** "8 beats", "1:02 – 1:15", "From 1:02", or null for no loop. */
internal fun beatLoopValue(l: SongLoop?): String? = when {
    l == null -> null
    l.toMs == null -> tr(R.string.loop_from, clock(l.fromMs))
    l.beats != null -> tr(R.string.loop_n_beats, l.beats)
    else -> "${clock(l.fromMs)} \u2013 ${clock(l.toMs)}"
}

/** Beat Loop: the next 4 to 32 beats again and again, or from one place to another marked by ear. */
@Composable
fun BeatLoopSheet(song: Song, onDismiss: () -> Unit) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val loop by c.player.loop.collectAsState()
    // null: listening for the song's beat.
    val beats by produceState<Boolean?>(null, song.id) { value = c.player.beatsFor(song.id) }
    var failed by remember(song.id) { mutableStateOf<Int?>(null) }
    ActionSheet(song.thumbnail, onDismiss) { _ ->
        ActionHeader(song.thumbnail, tr(R.string.beat_loop), beatLoopValue(loop) ?: tr(R.string.off))
        BeatLoopContent(
            loop, beats, failed,
            onBeats = { n -> scope.launch { failed = if (c.player.loopBeats(n)) null else R.string.loop_no_room } },
            onStart = { failed = null; c.player.markLoopStart() },
            onEnd = { scope.launch { failed = if (c.player.markLoopEnd()) null else R.string.loop_bad_length } },
            onStop = { failed = null; c.player.endLoop() },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BeatLoopContent(
    loop: SongLoop?, /** Whether the song has a clear beat (null: not known yet). */ beats: Boolean?, /** Why the last one couldn't be made. */ failed: Int?,
    onBeats: (Int) -> Unit, onStart: () -> Unit, onEnd: () -> Unit, onStop: () -> Unit,
) {
    val faint = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(tr(R.string.loop_next_beats), style = MaterialTheme.typography.titleSmall)
        if (beats == false) Text(tr(R.string.loop_no_beat), Modifier.testTag("loopNoBeat"), style = MaterialTheme.typography.bodyMedium, color = faint)
        else if (beats == null) Text(tr(R.string.loop_listening), Modifier.testTag("loopListening"), style = MaterialTheme.typography.bodyMedium, color = faint)
        else FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (n in BeatLoop.BEATS) PrismChip(loop?.beats == n, { onBeats(n) }, n.toString(), Modifier.testTag("loop-$n"))
        }
        Text(tr(R.string.loop_by_ear), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PrismOutlinedButton(onStart, Modifier.testTag("loopStart")) { Text(tr(R.string.loop_start_here)) }
            PrismOutlinedButton(onEnd, Modifier.testTag("loopEnd"), enabled = loop != null && loop.toMs == null) { Text(tr(R.string.loop_end_here)) }
        }
        failed?.let { Text(tr(it), Modifier.testTag("loopFailed").semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
        if (loop != null) PrismButton(onStop, Modifier.fillMaxWidth().testTag("loopStop")) { Text(tr(R.string.loop_stop)) }
        Spacer(Modifier.height(16.dp))
    }
}
