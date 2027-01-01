package com.aurix.studio

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import com.aurix.studio.data.foryou.Mix
import com.aurix.studio.data.lang.LanguageRule
import com.aurix.studio.data.lang.SuggestLanguage
import com.aurix.studio.data.model.AlbumItem
import com.aurix.studio.data.model.ArtistRef
import com.aurix.studio.data.model.Shelf
import com.aurix.studio.data.model.Song
import com.aurix.studio.data.model.SongItem
import com.aurix.studio.data.prefs.AppSettings
import com.aurix.studio.data.prefs.HomeSectionConfig
import com.aurix.studio.data.prefs.HomeSections
import com.aurix.studio.data.prefs.SectionStyle
import com.aurix.studio.data.prefs.ThemeMode
import com.aurix.studio.ui.Routes
import com.aurix.studio.ui.components.SectionHeader
import com.aurix.studio.ui.screens.HOME_QUICK
import com.aurix.studio.ui.screens.HomeLanguages
import com.aurix.studio.ui.screens.HomeQuickSongs
import com.aurix.studio.ui.screens.HomeStudio
import com.aurix.studio.ui.screens.LanguagePick
import com.aurix.studio.ui.screens.MixCards
import com.aurix.studio.ui.screens.homeQuick
import com.aurix.studio.ui.theme.AurixTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The top of Home: the four languages, the first songs, the mix cards and the studio's keys (pictures in `build/dj-screen/`). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h700dp-xhdpi", application = Application::class)
class HomeFrontTest {
    @get:Rule val compose = createComposeRule()

    private fun song(id: String, title: String, artist: String) = Song(id, title, listOf(ArtistRef(artist)), durationSec = 200)
    private val hindi = song("h", "Apna Bana Le", "Arijit Singh")
    private val punjabi = song("p", "Lover", "Diljit Dosanjh")
    private val bhojpuri = song("b", "Lollipop Lagelu", "Pawan Singh")
    private val haryanvi = song("y", "52 Gaj Ka Daman", "Renuka Panwar")
    private val picks = listOf(hindi, punjabi, bhojpuri, haryanvi)
    private val more = (1..6).map { song("p$it", "Song $it", "Nobody Known $it") }
    private val shelves = listOf(Shelf("Punjabi", items = (more + hindi).map { SongItem(it) }))
    private fun mix(id: String, songs: List<Song>) = Mix(id, "Daily Wave 1", "Arijit Singh, Jubin Nautiyal", emptyList(), 0xFFC8553D.toInt(), 0L, songs)

    @Test fun aSongsLanguageIsToldByWhoSingsIt() {
        fun of(s: Song) = LanguageRule.language(s.title, s.artists.map { it.name })
        assertEquals(listOf(SuggestLanguage.HINDI, SuggestLanguage.PUNJABI, SuggestLanguage.BHOJPURI, SuggestLanguage.HARYANVI), picks.map(::of))
        assertEquals("its title says so, whoever sings", SuggestLanguage.BHOJPURI, LanguageRule.language("New Bhojpuri Song", listOf("Arijit Singh")))
        assertNull(LanguageRule.language("Kesariya (Telugu)", listOf("Arijit Singh")))
        assertNull("a label has songs in all four", LanguageRule.language("Song", listOf("T-Series")))
    }

    @Test fun oneLanguageKeepsToItAndIsFilledFromItsOwnShelf() {
        val pick = LanguagePick(SuggestLanguage.PUNJABI, more + hindi)
        assertEquals(listOf("p", "p1", "p2", "p3"), homeQuick(picks, shelves, pick).map { it.id })
        assertTrue("a Hindi song in the Punjabi shelf stays out", !pick.takes(hindi) && pick.songs.none { it.id == "h" })
        assertEquals(HOME_QUICK, homeQuick(picks, shelves, null).size)
        assertTrue(homeQuick(emptyList(), emptyList(), pick = null).isEmpty())
        assertNull(pick.of(Shelf("Hits", items = listOf(SongItem(hindi), SongItem(punjabi)))))
        assertTrue(pick.takes(AlbumItem("a", "Punjabi Hits", "Album", null)))
    }

    @Test fun aMixIsShownWithEnoughOfTheLanguage() {
        val pick = LanguagePick(SuggestLanguage.PUNJABI, more)
        val shown = pick.mixes(listOf(mix("few", listOf(hindi, punjabi)), mix("m", more + hindi)))
        assertEquals(listOf("home:PUNJABI", "m"), shown.map { it.id })
        assertEquals(more.map { it.id }, shown.last().songs.map { it.id })
    }

    @Test fun onlyAnUntouchedHomeIsArrangedAnew() {
        fun s(key: String, style: SectionStyle = SectionStyle.CAROUSEL, visible: Boolean = true) = HomeSectionConfig(key, "x", visible, style)
        val old = listOf(
            s(HomeSections.GREETING, SectionStyle.HERO), s(HomeSections.QUICK_PICKS, SectionStyle.LIST), s(HomeSections.RECENT), s(HomeSections.SEASONAL),
            s(HomeSections.MADE_FOR_YOU), s(HomeSections.NEW_RELEASES), s(HomeSections.ON_REPEAT), s("${HomeSections.YT_PREFIX}mixed for you"),
        )
        assertEquals(HomeSections.initial, HomeSections.musicFirst(old))
        assertEquals("nothing is lost", old.map { it.key }.toSet(), HomeSections.initial.map { it.key }.toSet() - HomeSections.BECAUSE - HomeSections.PLAYLISTS)
        for (mine in listOf(old.reversed(), old.drop(1), old.map { if (it.key == HomeSections.RECENT) it.copy(visible = false) else it })) assertEquals(mine, HomeSections.musicFirst(mine))
    }

    private var language by mutableStateOf<SuggestLanguage?>(null)
    private val did = mutableListOf<String>()

    private fun show(dark: Boolean, fontScale: Float = 1f, loading: Boolean = false) {
        compose.setContent {
            val d = LocalDensity.current
            AurixTheme(AppSettings(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT), artworkColor = null) {
                CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale)) {
                    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                        HomeLanguages(language) { language = it }
                        HomeQuickSongs(if (loading) null else picks, { null }, onMenu = {}) { did += "play $it" }
                        SectionHeader("Aurix Mixes")
                        MixCards(listOf(mix("a", picks), mix("b", picks)), { did += "open ${it.id}" }) { did += "start ${it.id}" }
                        HomeStudio { did += it }
                        Box(Modifier)
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun shot(name: String) {
        val dir = File("build/dj-screen").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun everyKeyDoesWhatItSays() {
        show(dark = true)
        compose.onNodeWithTag("homeLanguage:ALL").assertIsSelected()
        shot("home-dark")
        compose.onNodeWithTag("homeLanguage:BHOJPURI").performClick()
        compose.onNodeWithTag("homeLanguage:BHOJPURI").assertIsSelected()
        assertEquals(SuggestLanguage.BHOJPURI, language)
        compose.onNodeWithText("Lover").performClick()
        for (tag in listOf("homeTileDj", "homeTileMashup", "homeTileEq", "homeTileYoutube")) compose.onNodeWithTag(tag).performClick()
        assertEquals(listOf("play 1", Routes.DJ, Routes.MASHUP, Routes.EQ, Routes.YOUTUBE), did)
    }

    @Test fun inTheLightThemeToo() { show(dark = false); shot("home-light") }

    @Test @Config(qualifiers = "w320dp-h900dp-xhdpi") fun onASmallPhoneWithLargeText() { show(dark = true, fontScale = 1.3f); shot("home-small") }

    @Test fun whileThePicksAreMadeTheirPlacesAreKept() { show(dark = true, loading = true); compose.onNodeWithTag("homeQuick").assertExists(); shot("home-loading") }
}
