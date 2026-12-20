package com.aurix.studio

import com.aurix.studio.data.prefs.HomeSectionConfig
import com.aurix.studio.data.prefs.HomeSections
import com.aurix.studio.data.prefs.HomeShortcut
import com.aurix.studio.data.prefs.LibraryTile
import com.aurix.studio.data.prefs.NavTab
import com.aurix.studio.data.prefs.SettingsRepository
import com.aurix.studio.data.prefs.parseTabNames
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Replay was taken out and the AI DJ has its place: what a phone stored before still reads, with the AI DJ there. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class RetiredReplayTest {
    private fun key(name: String) = stringPreferencesKey(name)

    @Test fun whatWasStoredForReplayIsTheAiDjsNow() = runBlocking {
        val r = SettingsRepository(RuntimeEnvironment.getApplication(), CoroutineScope(SupervisorJob() + Dispatchers.Default))
        val home = listOf(HomeSectionConfig("local:replay", "Replay teaser"), HomeSectionConfig(HomeSections.QUICK_PICKS, "Quick picks"))
        try {
            r.editNow {
                it.clear()
                it[key("nav_tabs")] = "HOME,REPLAY,LIBRARY"
                it[key("start_tab")] = "REPLAY"
                it[key("tab_names")] = "REPLAY=Mine"
                it[key("home_shortcuts")] = "LIKED,REPLAY"
                it[key("library_tiles")] = "REPLAY,DOWNLOADS"
                it[key("home_layout")] = Json.encodeToString(ListSerializer(HomeSectionConfig.serializer()), home)
            }
            val s = withTimeout(5_000) { r.stored.first { it.startTab == NavTab.DJ } }
            assertEquals(listOf(NavTab.HOME, NavTab.DJ, NavTab.LIBRARY), s.navTabs)
            assertEquals(mapOf(NavTab.DJ to "Mine"), s.tabNames)
            assertEquals(listOf(HomeShortcut.LIKED, HomeShortcut.DJ), s.home.shortcuts)
            assertEquals(listOf(LibraryTile.DJ, LibraryTile.DOWNLOADS), s.library.tiles)
            assertEquals(listOf(HomeSections.QUICK_PICKS), s.home.layout.map { it.key })
        } finally { r.editNow { it.clear() } }
    }

    @Test fun anOldLooksTabNameReadsToo() = assertEquals(mapOf(NavTab.HOME to "Start", NavTab.DJ to "Mix"), parseTabNames("HOME=Start|REPLAY=Mix"))
}
