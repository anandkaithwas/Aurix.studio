package com.aurix.studio.playback

import com.aurix.studio.AppContainer
import com.aurix.studio.R
import com.aurix.studio.record.RecordState
import com.aurix.studio.tr

/** What can be put on a key, a gesture or a quick control of the AI DJ's page. */
enum class DjAction {
    PLAY, PREVIOUS, NEXT, MIX_NOW, STAY, LET_GO, JUMP_BACK, JUMP_ON, LOOP, CUE_1, CUE_2, CUE_3, CUE_4, RECORD;

    val label: String get() = when (this) {
        PLAY -> tr(R.string.play_pause)
        PREVIOUS -> tr(R.string.widget_previous)
        NEXT -> tr(R.string.widget_next)
        MIX_NOW -> tr(R.string.dj_mix_now)
        STAY -> tr(R.string.dj_stay)
        LET_GO -> tr(R.string.dj_let_go)
        JUMP_BACK -> tr(R.string.dj_back_beats, BEATS)
        JUMP_ON -> tr(R.string.dj_on_beats, BEATS)
        LOOP -> tr(R.string.dj_loop_beats, BEATS)
        CUE_1, CUE_2, CUE_3, CUE_4 -> tr(R.string.dj_cue_n, ordinal - CUE_1.ordinal + 1)
        RECORD -> tr(R.string.dj_record)
    }

    /** Does it, to the song playing. Returns what to say when it couldn't be done. */
    suspend fun run(c: AppContainer): Int? {
        val p = c.player
        when (this) {
            PLAY -> p.togglePlay()
            PREVIOUS -> p.previous()
            NEXT -> p.next()
            MIX_NOW -> if (!p.djMixNow()) return R.string.dj_mix_not_now
            STAY -> if (c.dj.on.value) p.djTake { it.copy(stay = !it.stay, now = false) } else return R.string.dj_mix_not_now
            LET_GO -> p.djTake(null)
            JUMP_BACK -> if (!p.beatJump(-BEATS)) return R.string.loop_no_room
            JUMP_ON -> if (!p.beatJump(BEATS)) return R.string.loop_no_room
            LOOP -> if (p.loop.value != null) p.endLoop() else if (!p.loopBeats(BEATS)) return R.string.loop_no_room
            CUE_1, CUE_2, CUE_3, CUE_4 -> p.cue(ordinal - CUE_1.ordinal)
            RECORD -> if (c.mixRecorder.state.value is RecordState.Recording) c.mixRecorder.stop() else c.mixRecorder.start()
        }
        return null
    }

    companion object { const val BEATS = 4 }
}
