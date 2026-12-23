package com.aurix.studio

import com.aurix.studio.playback.djintelligence.DjSkillRuntime

/** One process-wide on-device DJ skill runtime, exposed through the existing hand-wired container. */
object DjSkillRuntimeAccess {
    val instance: DjSkillRuntime by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { DjSkillRuntime() }
}

/** Access from AI DJ orchestration as container.djSkills without adding a second dependency-injection framework. */
val AppContainer.djSkills: DjSkillRuntime
    get() = DjSkillRuntimeAccess.instance
