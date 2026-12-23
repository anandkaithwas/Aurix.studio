package com.aurix.studio

import com.aurix.studio.playback.djintelligence.DjBrainFacade
import com.aurix.studio.playback.djintelligence.DjSkillRuntime

/** Process-wide skill runtime and brain, using the app's existing hand-wired container. */
object DjSkillRuntimeAccess {
    val instance: DjSkillRuntime by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { DjSkillRuntime() }
}

/** The runtime and brain are built from AppContainer's single authoritative MixTempo scanner. */
val AppContainer.djSkills: DjSkillRuntime
    get() = DjSkillRuntimeAccess.instance

val AppContainer.djBrain: DjBrainFacade
    get() = DjBrainFacade(mixTempo)
