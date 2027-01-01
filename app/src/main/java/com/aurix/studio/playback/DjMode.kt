package com.aurix.studio.playback

import com.aurix.studio.R
import com.aurix.studio.tr
import com.aurix.studio.trp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * DJ mode's state (switched on in the queue, or by "Play as a DJ set"): while it's on, the playback service scans the
 * songs ahead for their key and tempo and puts them in an order that blends ([DjSequencer]), with Crossfade and beat
 * matching on. It's for the queue it was turned on in: a new queue starts with it off.
 */
class DjMode {
    private val _on = MutableStateFlow(false)
    val on: StateFlow<Boolean> = _on
    @Volatile var onNow = false
        private set

    /** How the songs ahead are getting on (null while off). */
    private val _progress = MutableStateFlow<DjProgress?>(null)
    val progress: StateFlow<DjProgress?> = _progress

    /** Bumped as songs' keys and tempos come in (the queue's badges show them). */
    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision

    /** Bumped to look at the songs ahead again (another choice of network). */
    private val _rescan = MutableStateFlow(0)
    val rescan: StateFlow<Int> = _rescan

    /** How many of the next hand-overs are ready on the decks (null while off). */
    private val _decks = MutableStateFlow<com.aurix.studio.playback.stem.DeckProgress?>(null)
    val decks: StateFlow<com.aurix.studio.playback.stem.DeckProgress?> = _decks
    internal fun setDecks(p: com.aurix.studio.playback.stem.DeckProgress?) { _decks.value = p }

    private val _hands = MutableStateFlow(DjHands())
    /** What the listener decides themselves about the song playing and the blend out of it. */
    val hands: StateFlow<DjHands> = _hands
    /** [change] to what's decided for [songId]; what was decided for another song is over. */
    fun take(songId: String, change: (DjHands) -> DjHands) = _hands.update { change(if (it.songId == songId) it else DjHands(songId)).copy(songId = songId) }
    /** Back to the AI DJ: all of it, or only what was for a song other than [songId]. */
    fun letGo(songId: String? = null) = _hands.update { if (songId != null && it.songId == songId) it else DjHands() }

    fun setOn(v: Boolean) {
        onNow = v
        _on.value = v
        if (!v) { _progress.value = null; letGo() }
    }

    /** Looks at the songs ahead again: what they may be read over has changed. */
    fun rescan() = _rescan.update { it + 1 }

    /** Bumped when Shuffle is pressed with DJ mode on (#374): the playback service deals a new DJ set. */
    private val _newSets = MutableStateFlow(0)
    val newSets: StateFlow<Int> = _newSets

    /** A new DJ set: another song next, the rest in the order that follows on from it. */
    fun newSet() = _newSets.update { it + 1 }

    internal fun setProgress(p: DjProgress?) { _progress.value = p }
    internal fun bump() = _revision.update { it + 1 }
}

/**
 * The songs DJ mode is looking at: [looked] of [all] done, [keyed] with a key and tempo read, [needNetwork] left
 * because they'd have to be downloaded and that isn't allowed now (mobile data).
 */
data class DjProgress(val looked: Int, val all: Int, val keyed: Int, val needNetwork: Int = 0)

/** How the Crossfade settings read while DJ mode is on. Pure, so each case is a plain unit test ([DjBlendTest]). */
object DjBlend {
    /**
     * Whether blends work out their own length ([MixEngine.autoLengthMs]): as the listener set it, and in DJ mode
     * unless they set a fixed length (#502: Crossfade on, not Automatic). With Crossfade off DJ mode blends anyway, at
     * the automatic length (the length stored for Off isn't one they chose to hear).
     */
    fun automatic(mixOn: Boolean, mixAuto: Boolean, dj: Boolean): Boolean = if (dj) mixAuto || !mixOn else mixAuto

    /**
     * Whether DJ mode's keys may stretch or cut a blend's length ([MixEngine]'s harmonic): only a length worked out
     * ([automatic]); a fixed one is the listener's (#502).
     */
    fun keysSetLength(dj: Boolean, automatic: Boolean): Boolean = dj && automatic
}

/** What the queue says about DJ mode, honestly: it only claims an order it has. */
object DjStatus {
    fun of(p: DjProgress?): String = when {
        p == null || p.all == 0 -> tr(R.string.dj_mode)
        // Songs waiting for Wi-Fi aren't being read: they're said apart, not counted as done.
        p.looked < p.all -> {
            val reading = tr(R.string.dj_mode_reading_keys_and_tempos, p.looked - p.needNetwork, p.all - p.needNetwork)
            if (p.needNetwork > 0) tr(R.string.wait_for_wi_fi, reading, p.needNetwork) else reading
        }
        p.needNetwork > 0 && p.keyed < MIN_ORDERED -> trp(R.plurals.dj_keys_wait_for_wifi, p.needNetwork)
        p.keyed < MIN_ORDERED -> tr(R.string.dj_mode_no_clear_keys_to)
        p.keyed < p.all ->
            trp(R.plurals.dj_n_of_songs_in_key, p.all, p.keyed, p.all) + (if (p.needNetwork > 0) tr(R.string.the_rest_wait_for_wi_fi) else tr(R.string.the_rest_stay_put))
        else -> tr(R.string.dj_mode_in_key_order_beat)
    }

    /** The next song plus two to order after it. */
    private const val MIN_ORDERED = 3
}
