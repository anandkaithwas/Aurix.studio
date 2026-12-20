package com.aurix.studio.playback

/**
 * Which song opens the AI DJ's set. A DJ set opens on a song's intro, the way a DJ starts one: the first song plays from
 * its start, and every song after it comes in at its excerpt ([DjSegment.startMs]). Its excerpt's end still holds, so
 * the set moves on where it was planned to.
 *
 * Whichever comes first sets the opener: the AI DJ being turned on with a song there ([djOn]), or the first song that
 * starts after that ([started]). Once another song has started, the set is under way, and the opener coming round again
 * comes in at its excerpt like the rest.
 */
internal class DjOpener {
    private var opener: String? = null
    private var chosen = false
    private var underWay = false

    /** The AI DJ was turned on; [playingId] is the song there now, if any. */
    @Synchronized
    fun djOn(playingId: String?) {
        underWay = false
        opener = playingId
        chosen = playingId != null
    }

    /** The AI DJ was turned off: the next set has its own opener. */
    @Synchronized
    fun djOff() {
        opener = null
        chosen = false
        underWay = false
    }

    /** [songId] starts while the AI DJ is on. True when it opens the set, so it plays from its start. */
    @Synchronized
    fun started(songId: String): Boolean {
        if (!chosen) {
            opener = songId
            chosen = true
        }
        if (songId != opener) underWay = true
        return songId == opener && !underWay
    }
}
