package com.aurix.studio.data

import android.content.Context
import android.view.KeyEvent
import com.aurix.studio.playback.DjAction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The panels of the AI DJ's page under its console. The keys to its other pages are always there, or nothing could be put back. */
enum class DjPanel { LANES, QUICK, VISUAL, BLEND, PADS, SET, REPORT, MOODS, NEXT }

/** How the DJ page's visualizer draws the music. */
enum class DjVisual { BARS, WAVE, RING, MIRROR }

/** What a finger on a playing record can do. */
enum class DjGesture { DOUBLE_TAP, LONG_PRESS, SWIPE_LEFT, SWIPE_RIGHT }

/** Which panels are shown, in which order. [open]: the blend, the pads and the set lie open under each other instead of behind tabs. */
@Serializable
data class DjLayout(val panels: List<DjPanel>, val open: Boolean = false) {
    companion object {
        val STANDARD = DjLayout(listOf(DjPanel.LANES, DjPanel.BLEND, DjPanel.PADS, DjPanel.SET, DjPanel.REPORT, DjPanel.MOODS, DjPanel.NEXT))
        /** The ones the app brings, by names that are the same in every language, as the moods' are. */
        val BUILT_IN = listOf(
            "Standard" to STANDARD,
            "Performer" to DjLayout(listOf(DjPanel.LANES, DjPanel.QUICK, DjPanel.PADS, DjPanel.BLEND, DjPanel.NEXT), open = true),
            "Analyst" to DjLayout(listOf(DjPanel.LANES, DjPanel.REPORT, DjPanel.BLEND, DjPanel.SET, DjPanel.NEXT, DjPanel.MOODS), open = true),
            "Show" to DjLayout(listOf(DjPanel.VISUAL, DjPanel.LANES, DjPanel.QUICK, DjPanel.MOODS, DjPanel.NEXT)),
            "Simple" to DjLayout(listOf(DjPanel.MOODS, DjPanel.NEXT)),
        )
    }
}

/** Everything the listener set up of the AI DJ's page. */
@Serializable
data class DjSetup(
    val layout: DjLayout = DjLayout.STANDARD,
    /** The listener's own layouts. */
    val saved: List<DjLayout> = emptyList(),
    /** A console theme's name; null: another look each time. */
    val theme: String? = null,
    val visual: DjVisual = DjVisual.BARS,
    val quick: List<DjAction> = listOf(DjAction.MIX_NOW, DjAction.JUMP_BACK, DjAction.LOOP, DjAction.JUMP_ON, DjAction.CUE_1),
    val gestures: Map<DjGesture, DjAction> = mapOf(DjGesture.DOUBLE_TAP to DjAction.MIX_NOW, DjGesture.LONG_PRESS to DjAction.LOOP, DjGesture.SWIPE_LEFT to DjAction.JUMP_BACK, DjGesture.SWIPE_RIGHT to DjAction.JUMP_ON),
    /** By Android's key code. */
    val keys: Map<Int, DjAction> = KEYS,
) {
    /** [a] on key [code] and on no other; [code] null: on none. */
    fun key(a: DjAction, code: Int?): DjSetup = copy(keys = keys.filterValues { it != a }.filterKeys { it != code } + if (code != null) mapOf(code to a) else emptyMap())

    fun move(p: DjPanel, by: Int): DjSetup {
        val at = layout.panels.indexOf(p); val to = at + by
        if (at < 0 || to !in layout.panels.indices) return this
        return copy(layout = layout.copy(panels = layout.panels.toMutableList().apply { removeAt(at); add(to, p) }))
    }

    fun show(p: DjPanel, on: Boolean): DjSetup = copy(layout = layout.copy(panels = if (on) layout.panels - p + p else layout.panels - p))

    companion object {
        const val MOST_QUICK = 6
        const val MOST_SAVED = 5
        /** Letters and digits only: the arrows, Space and Enter move through the page for who uses it by keyboard. */
        val KEYS = mapOf(
            KeyEvent.KEYCODE_P to DjAction.PLAY, KeyEvent.KEYCODE_B to DjAction.PREVIOUS, KeyEvent.KEYCODE_N to DjAction.NEXT, KeyEvent.KEYCODE_M to DjAction.MIX_NOW,
            KeyEvent.KEYCODE_S to DjAction.STAY, KeyEvent.KEYCODE_A to DjAction.LET_GO, KeyEvent.KEYCODE_Z to DjAction.JUMP_BACK, KeyEvent.KEYCODE_X to DjAction.JUMP_ON,
            KeyEvent.KEYCODE_L to DjAction.LOOP, KeyEvent.KEYCODE_1 to DjAction.CUE_1, KeyEvent.KEYCODE_2 to DjAction.CUE_2, KeyEvent.KEYCODE_3 to DjAction.CUE_3,
            KeyEvent.KEYCODE_4 to DjAction.CUE_4, KeyEvent.KEYCODE_R to DjAction.RECORD,
        )
        /** Whether a shortcut can be put on [code]: a key with a letter, a digit or an F on it. */
        fun takes(code: Int): Boolean = code in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z || code in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 || code in KeyEvent.KEYCODE_F1..KeyEvent.KEYCODE_F12
        fun nameOf(code: Int): String = when (code) {
            in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z -> ('A' + (code - KeyEvent.KEYCODE_A)).toString()
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> ('0' + (code - KeyEvent.KEYCODE_0)).toString()
            in KeyEvent.KEYCODE_F1..KeyEvent.KEYCODE_F12 -> "F" + (code - KeyEvent.KEYCODE_F1 + 1)
            else -> code.toString()
        }
    }
}

/** Keeps the [DjSetup] on the phone (and in its backups), and hands a keyboard's keys to the AI DJ's page while that's open. */
class DjSetupStore(context: Context) {
    private val prefs = context.getSharedPreferences("dj_setup", Context.MODE_PRIVATE)
    private val _flow = MutableStateFlow(decode(prefs.getString("setup", null)))
    val flow: StateFlow<DjSetup> = _flow

    fun change(with: (DjSetup) -> DjSetup) { _flow.value = with(_flow.value); prefs.edit().putString("setup", encode(_flow.value)).apply() }

    /** What a shortcut does while the AI DJ's page is in front; null: it isn't. */
    var onAction: ((DjAction) -> Unit)? = null
    /** The setup page waits for a key to put something on. */
    var onKey: ((Int) -> Unit)? = null

    /** A key of a connected keyboard was pressed. True: it was one of the AI DJ's. */
    fun pressed(event: KeyEvent): Boolean {
        if (onKey == null && onAction == null || event.isCtrlPressed || event.isAltPressed || event.isMetaPressed || !DjSetup.takes(event.keyCode)) return false
        onKey?.let { take -> if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) take(event.keyCode); return true }
        val does = flow.value.keys[event.keyCode] ?: return false
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) onAction?.invoke(does)
        return true
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; encodeDefaults = true }
        internal fun encode(s: DjSetup): String = json.encodeToString(DjSetup.serializer(), s)
        /** What can't be read (another version's) is as the app brings it. */
        internal fun decode(s: String?): DjSetup = s?.let { runCatching { json.decodeFromString(DjSetup.serializer(), it) }.getOrNull() } ?: DjSetup()
    }
}
