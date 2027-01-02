package com.aurix.studio.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.aurix.studio.AppContainer
import com.aurix.studio.R
import com.aurix.studio.data.model.Song
import com.aurix.studio.playback.BeatClock
import com.aurix.studio.playback.DjFlow
import com.aurix.studio.playback.DjPersonality
import com.aurix.studio.playback.DjScene
import com.aurix.studio.playback.DjSegmentPlanner
import com.aurix.studio.playback.DjSkillBook
import com.aurix.studio.playback.DjTask
import com.aurix.studio.playback.Energy
import com.aurix.studio.playback.PhraseMap
import com.aurix.studio.playback.QueueKind
import com.aurix.studio.playback.QueueSource
import com.aurix.studio.record.MixRecorder
import com.aurix.studio.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun energyOf(c: AppContainer, id: String): Int? = Energy.level(c, id)

/** How many songs make a set of [minutes], as much of each being played as the DJ's skills have it in [mood]. */
internal fun songsFor(minutes: Int, mood: DjPersonality, flow: DjFlow): Int {
    val each = DjSkillBook.ask(DjTask.EXCERPT, DjScene(mood, flow)).playMs ?: DjSegmentPlanner.DEFAULT_LENGTH_MS
    return Math.ceil(minutes * 60_000.0 / each).toInt().coerceAtLeast(2)
}

/** The desk's state and what its keys do, for the song [current] and the one on the [other] deck. [own]: the listener's own songs a set can be made of. */
@Composable
internal fun rememberDesk(c: AppContainer, current: Song?, other: Song?, revision: Int, mood: DjPersonality, flow: DjFlow, own: List<Song>, onFailed: () -> Unit): Pair<DjDeskState, DjDeskActions> {
    val player = c.player
    val scope = rememberCoroutineScope()
    val waves by c.waves.stamp.collectAsState()
    val mark by c.mixState.mark.collectAsState()
    val hands by c.dj.hands.collectAsState()
    val loop by player.loop.collectAsState()
    val cueStamp by c.djCues.stamp.collectAsState()
    val record by c.mixRecorder.state.collectAsState()
    val mixes by c.mixRecorder.made.collectAsState()
    val sound = rememberMadeSound()
    var said by remember(current?.id) { mutableStateOf<Int?>(null) }
    var building by remember { mutableStateOf(false) }
    val playing by produceState<DeckSong?>(null, current?.id, waves, revision) { value = deckSong(c, current) }
    val waiting by produceState<DeckSong?>(null, other?.id, waves, revision) { value = deckSong(c, other) }
    val cues = remember(current?.id, cueStamp) { current?.let { c.djCues.of(it.id) }.orEmpty() }
    /** Does [what] and says [no] where it couldn't be done. */
    fun pad(no: Int, what: suspend () -> Boolean) { scope.launch { said = if (what()) null else no } }
    val state = DjDeskState(
        // Never the last song's lane under a new one.
        playing = playing?.takeIf { it.id == current?.id }, other = waiting?.takeIf { it.id == other?.id },
        blendAtMs = mark?.takeIf { it.songId == current?.id }?.startMs, blendMs = mark?.lengthMs ?: 0,
        hands = hands.takeIf { it.songId == current?.id } ?: com.aurix.studio.playback.DjHands(),
        cues = cues, loop = loop, said = said, building = building,
        record = record, canRecord = MixRecorder.SUPPORTED, mixes = mixes, mixPlaying = sound.playing,
    )
    val app = androidx.compose.ui.platform.LocalContext.current
    val actions = DjDeskActions(
        seekTo = { player.seekTo((it * player.duration).toLong()) },
        move = { m -> player.djTake { it.copy(move = m) } },
        beats = { n -> player.djTake { it.copy(beats = n) } },
        stay = { on -> player.djTake { it.copy(stay = on, now = false) } },
        mixNow = { pad(R.string.dj_mix_not_now) { player.djMixNow() } },
        letGo = { player.djTake(null) },
        cue = { i -> scope.launch { player.cue(i) } },
        clearCue = { i -> current?.let { c.djCues.set(it.id, i, null) } },
        jump = { n -> pad(R.string.loop_no_room) { player.beatJump(n) } },
        loop = { n -> pad(R.string.loop_no_room) { player.loopBeats(n) } },
        endLoop = { player.endLoop() },
        build = { minutes ->
            if (!building) {
                building = true
                scope.launch {
                    try {
                        val n = songsFor(minutes, mood, flow)
                        val looked = runCatching { c.languages.moodSet(mood) }.getOrElse { if (it is CancellationException) throw it else emptyList() }
                        // The usual mood starts from the listener's own songs; the others from theirs.
                        val songs = (if (mood == DjPersonality.SMOOTH) own + looked else looked + own).distinctBy { it.id }.take(n)
                        if (songs.size >= 2) player.playDjSet(songs, QueueSource(QueueKind.PLAYLIST, mood.label)) else onFailed()
                    } finally { building = false }
                }
            }
        },
        record = { c.mixRecorder.start() },
        stopRecord = { c.mixRecorder.stop() },
        playMix = { m -> if (player.isPlaying.value) player.togglePlay(); sound.toggle(m.id, c.mixRecorder.fileOf(m)) },
        saveMix = { m -> scope.launch { saveMade(app, c.mixRecorder.fileOf(m), m.title) } },
        shareMix = { m -> shareMade(app, c.mixRecorder.fileOf(m), m.title, "audio/mp4") },
        deleteMix = { m -> if (sound.id == m.id) sound.stop(); c.mixRecorder.delete(m) },
        run = { a -> scope.launch { said = a.run(c) } },
        nextVisual = { c.djSetup.change { s -> s.copy(visual = com.aurix.studio.data.DjVisual.entries.let { it[(s.visual.ordinal + 1) % it.size] }) } },
    )
    return state to actions
}

private suspend fun deckSong(c: AppContainer, song: Song?): DeckSong? = if (song == null) null else withContext(Dispatchers.IO) {
    val tempo = c.mixTempo.cached(song.id)
    val clock = BeatClock.of(c.waves.beats(song.id), tempo)
    val shape = c.waves.shape(song.id)
    val length = (song.durationSec * 1000L).takeIf { it > 0 } ?: shape?.let { it.seconds * 1000L } ?: 0L
    DeckSong(song.id, shape?.energy ?: c.waves.get(song.id)?.let { w -> FloatArray(w.size) { w[it] * w[it] } }, length, clock, PhraseMap.of(clock, shape))
}
