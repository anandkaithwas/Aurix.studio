package com.aurix.studio.playback

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.aurix.studio.ui.theme.AppIcon
import com.aurix.studio.ui.theme.AppIcons
import com.aurix.studio.playback.stem.PcmDeckBuffer
import com.aurix.studio.playback.stem.StemMixerProcessor

// Android Auto shows a media app with its media service's own icon, not the launcher's, and services have no aliases:
// so there's one playback service per app icon, each declared with that icon in the manifest, and only the one for
// the chosen icon is enabled. They're all the same service.
class PlaybackServiceSpectrum : PlaybackService()
class PlaybackServiceSolid : PlaybackService()
class PlaybackServiceLight : PlaybackService()
class PlaybackServiceWave : PlaybackService()
class PlaybackServiceMidnight : PlaybackService()
// 1.7.7's icons.
class PlaybackServiceDusk : PlaybackService()
class PlaybackServicePaper : PlaybackService()
class PlaybackServiceNeon : PlaybackService()
class PlaybackServicePastel : PlaybackService()
class PlaybackServiceLine : PlaybackService()
class PlaybackServiceGold : PlaybackService()

object PlaybackServices {
    /** The playback service class running in this process, if one is. */
    @Volatile var running: Class<out PlaybackService>? = null
    /** Debug builds only, for the in-app tests: hands the running service a player error, as if the player had one. */
    @Volatile var failForTest: ((androidx.media3.common.PlaybackException) -> Unit)? = null
    /** Debug builds only, for the in-app tests: Prism swiped away from Recents (#274). */
    @Volatile var taskRemovedForTest: (() -> Unit)? = null
    /** Debug builds only, for the in-app tests: the running service's own player, for what it reports (GaplessAppTest). */
    @Volatile var playerForTest: androidx.media3.exoplayer.ExoPlayer? = null
    /** Debug builds only, for the in-app tests: the running service's skip-blend (SkipBlendTest: no second player left). */
    @Volatile var skipFadeForTest: SkipFade? = null
    /** Debug builds only, for the in-app tests: the running service's crossfade engine (AutomixAppTest: its moves). */
    @Volatile var mixForTest: MixEngine? = null
    /** The live AI DJ's deck attachment route into the currently running playback service. */
    @Volatile var attachStemDecks: ((String?, String?, PcmDeckBuffer?, PcmDeckBuffer?, StemMixerProcessor.Levels, StemMixerProcessor.Levels) -> Boolean)? = null
    /** Reads the running output sink's PCM rate for preparing resampled live decks. */
    @Volatile var liveStemOutputRate: (() -> Int)? = null

    /** Installs two pre-buffered stem decks in the active playback service's output processor. */
    fun setLiveStemDecks(
        deckA: PcmDeckBuffer?,
        deckB: PcmDeckBuffer? = null,
        levelsA: StemMixerProcessor.Levels = StemMixerProcessor.Levels(),
        levelsB: StemMixerProcessor.Levels = StemMixerProcessor.Levels(),
    ): Boolean = attachStemDecks?.invoke(null, null, deckA, deckB, levelsA, levelsB) ?: false

    /**
     * Installs a pair for the AI DJ handover path. Deck A must contain [outgoingId] and deck B
     * [incomingId]; the MixEngine will refuse stem-backed execution if the planned pair differs.
     */
    fun setLiveDjStemDecks(
        outgoingId: String,
        incomingId: String,
        deckA: PcmDeckBuffer,
        deckB: PcmDeckBuffer,
        levelsA: StemMixerProcessor.Levels = StemMixerProcessor.Levels(),
        levelsB: StemMixerProcessor.Levels = StemMixerProcessor.Levels(),
    ): Boolean {
        require(outgoingId.isNotBlank() && incomingId.isNotBlank() && outgoingId != incomingId)
        return attachStemDecks?.invoke(outgoingId, incomingId, deckA, deckB, levelsA, levelsB) ?: false
    }

    /** 0 until the sink has configured; callers should wait rather than guess a rate. */
    fun liveStemSampleRate(): Int = liveStemOutputRate?.invoke()?.takeIf { it > 0 } ?: 0

    fun classFor(icon: AppIcon): Class<out PlaybackService> = when (icon) {
        AppIcon.CLASSIC -> PlaybackService::class.java
        AppIcon.SPECTRUM -> PlaybackServiceSpectrum::class.java
        AppIcon.SOLID -> PlaybackServiceSolid::class.java
        AppIcon.LIGHT -> PlaybackServiceLight::class.java
        AppIcon.WAVE -> PlaybackServiceWave::class.java
        AppIcon.MIDNIGHT -> PlaybackServiceMidnight::class.java
        AppIcon.DUSK -> PlaybackServiceDusk::class.java
        AppIcon.PAPER -> PlaybackServicePaper::class.java
        AppIcon.NEON -> PlaybackServiceNeon::class.java
        AppIcon.PASTEL -> PlaybackServicePastel::class.java
        AppIcon.LINE -> PlaybackServiceLine::class.java
        AppIcon.GOLD -> PlaybackServiceGold::class.java
    }

    /**
     * The service to connect to: the one running, or (none running) the one for the current app icon, enabled now and
     * the others disabled. Never switched while one runs: disabling a running service's component stops it, music and
     * all, so a new icon reaches Android Auto the next time playback starts from scratch.
     */
    fun target(context: Context): Class<out PlaybackService> {
        running?.let { return it }
        val want = classFor(AppIcons.current(context))
        runCatching {
            val pm = context.packageManager
            pm.setComponentEnabledSetting(ComponentName(context, want), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
            AppIcon.entries.map { classFor(it) }.filter { it != want }.forEach { cls ->
                val cn = ComponentName(context, cls)
                if (pm.getComponentEnabledSetting(cn) != PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                    pm.setComponentEnabledSetting(cn, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
                }
            }
        }
        return want
    }
}
