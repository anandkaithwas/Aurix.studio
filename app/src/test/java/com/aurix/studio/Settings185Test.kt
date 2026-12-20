package com.aurix.studio

import com.aurix.studio.data.prefs.AppSettings
import com.aurix.studio.data.prefs.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.8.5's new stored settings: pausing face down and the small cover's tap over the lyrics (#464). All off until the listener turns them on, each comes back from the store, none travels in a Look (they're how
 * Prism behaves), all travel in a backup.
 */
@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34], application = android.app.Application::class)
class Settings185Test {
    private val names = setOf("face_down_pause", "lyrics_cover_plays")

    private fun withStore(block: suspend (SettingsRepository) -> Unit): Unit = runBlocking {
        val r = SettingsRepository(org.robolectric.RuntimeEnvironment.getApplication(), CoroutineScope(SupervisorJob() + Dispatchers.Default))
        r.editNow { it.clear() }
        try { block(r) } finally { r.editNow { it.clear() } }
    }

    private suspend fun SettingsRepository.storedWhen(until: (AppSettings) -> Boolean): AppSettings = withTimeout(5_000) { stored.first(until) }

    @Test
    fun allOffByDefault() {
        val b = AppSettings().behavior
        assertFalse(b.faceDownPause)
        assertFalse(b.lyricsCoverPlays)
    }

    @Test
    fun eachSetterComesBackFromTheStore() = withStore { r ->
        assertEquals(AppSettings().behavior, r.storedWhen { true }.behavior)
        r.setFaceDownPause(true)
        r.setLyricsCoverPlays(true)
        val s = r.storedWhen { it.behavior.faceDownPause && it.behavior.lyricsCoverPlays }
        assertTrue(s.behavior.faceDownPause)
        r.setFaceDownPause(false)
        assertTrue("the other stays", r.storedWhen { !it.behavior.faceDownPause }.behavior.lyricsCoverPlays)
    }

    @Test
    fun noneTravelsInALookAllInABackup() = withStore { r ->
        assertTrue(r.allKeyNames.containsAll(names))
        assertTrue(r.notLookNames.containsAll(names))
        assertTrue((r.lookKinds.keys intersect names).isEmpty())
        r.setFaceDownPause(true)
        r.setLyricsCoverPlays(true)
        r.storedWhen { it.behavior.faceDownPause && it.behavior.lyricsCoverPlays }
        val backup = r.forBackup(settings = true, accounts = false)
        assertEquals(names.associateWith { "b:true" }, backup.filterKeys { it in names })
        // A Look applied over them leaves them as they are.
        r.applyLook(emptyMap())
        assertTrue(r.storedWhen { true }.behavior.faceDownPause)
    }
}
