package com.aurix.studio

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.aurix.studio.data.prefs.AppSettings
import com.aurix.studio.data.prefs.ThemeMode
import com.aurix.studio.data.spotify.Spotify
import com.aurix.studio.data.spotify.SpotifyOAuth
import com.aurix.studio.data.spotify.SpotifyStore
import kotlinx.coroutines.flow.MutableStateFlow
import com.aurix.studio.ui.screens.SettingsIndex
import com.aurix.studio.ui.screens.settings.SettingsMap
import com.aurix.studio.ui.screens.settings.SettingsPageId
import com.aurix.studio.ui.screens.settings.SettingsRowValue
import com.aurix.studio.ui.screens.settings.SettingsTags
import com.aurix.studio.ui.screens.settings.SettingsTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Settings → Accounts & sharing: four groups within their budgets, account and history navigation, Spotify's
 * "How to connect" sheet, sharing controls, reset behavior, legacy routes, and layout at light, dark, Performance
 * mode, and large text.
 *
 * Nothing here reaches a service: no Spotify switch is turned on and Connect is never tapped.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h4000dp-xhdpi", application = android.app.Application::class)
class AccountsSharingPageTest : ListeningPageHarness(SettingsPageId.ACCOUNTS_SHARING) {
    private fun t(id: Int, vararg args: Any) = tr(id, *args)
    private val me = SettingsPageId.ACCOUNTS_SHARING

    private val accounts = t(R.string.accounts)
    private val sharing = t(R.string.sharing_and_links)
    private val prismAccount = t(R.string.prism_account)
    private val youtubeMusic = t(R.string.youtube_music_2)
    private val history = t(R.string.cn_youtube_history)
    private val links = t(R.string.links_you_share)
    private val openLinks = t(R.string.open_youtube_music_links_in_prism)
    private val notConnected = t(R.string.cn_not_connected)

    /** `ConnectTags`: a line and a paragraph of a sheet's content, the Client ID's field and Connect. */

    /** A row by its title alone (a row's value can be another row's title: "YouTube Music"). */
    private fun titled(title: String): SemanticsNode = rows().single { it.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text == title }
    private fun hasTitled(title: String) = rows().any { it.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text == title }
    private fun value(title: String): String = titled(title).config[SettingsRowValue]
    private fun type(title: String): String = titled(title).config[SemanticsProperties.TestTag]

    /** The titles over the page's cards. */
    private fun headings(): List<String> = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading) and hasAnyAncestor(hasTestTag(SettingsTags.GROUP)))
        .fetchSemanticsNodes().mapNotNull { it.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text }

    private fun texts(tag: String): List<String> = compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes()
        .flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }

    private fun saveNode(tag: String, name: String): File {
        val shot = compose.onNodeWithTag(tag).captureToImage().asAndroidBitmap()
        val dir = File("build/settings-pages/accounts-sharing").apply { mkdirs() }
        return File(dir, "$name.png").also { f -> f.outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }

        private fun route(): String? = navController?.currentDestination?.route

    @Test fun threeGroupsWithinTheBudgets() {
        show()
        assertBudgets("defaults")
        assertEquals(listOf(4, 1, 2), groupSizes())
        assertEquals(0, changedRows())
        // Accounts and Sharing carry the page headings; Last.fm is its own card.
        assertEquals(listOf(accounts, sharing), headings())
        assertTrue(headings().none { it == me.title })

        assertEquals(SettingsTags.ROW_LINK, type(prismAccount))
        assertEquals(t(R.string.cn_not_set_up), value(prismAccount))
        assertEquals(SettingsTags.ROW_LINK, type(youtubeMusic))
        assertEquals(t(R.string.tv_not_signed_in), value(youtubeMusic))
        assertEquals(SettingsTags.ROW_LINK, type(history))
        assertEquals(t(R.string.ytlive_connection_signed_out), value(history))
        // Last.fm: "Last.fm" · Not connected (W47, 1.8.7.6: a plain name, as Spotify's row), or (a copy built without
        // Last.fm's key) a row that says so.
        if (container.lastFm.available) {
            assertEquals(SettingsTags.ROW_LINK, type("Last.fm"))
            assertEquals(notConnected, value("Last.fm"))
        } else {
            assertEquals(t(R.string.this_copy_of_prism_was_built), value("Last.fm"))
        }
        assertEquals(SettingsTags.ROW_PICK, type(links))
        assertEquals(youtubeMusic, value(links))
        assertEquals(SettingsTags.ROW_LINK, type(openLinks))
        assertTrue(value(openLinks).isNotBlank())

        // sentences that sat under the old rows.
        for (id in listOf(
        )) {
            assertEquals(t(id), 0, compose.onAllNodes(hasText(t(id))).fetchSemanticsNodes().size)
        }
    }

    /** The remaining stored setting on this page has its control here, and it stores it. */
    @Test fun everyStoredSettingHasItsControl() {
        val d = AppSettings()
        show()
        tap(links)
        assertEquals(2, compose.onAllNodes(hasTestTag(SettingsTags.SHEET_OPTION)).fetchSemanticsNodes().size)
        swipeSheetAway()
        assertEquals("a sheet swiped away changes nothing", d.shareYoutubeLinks, stored.shareYoutubeLinks)
        pick(links, t(R.string.youtube))
        until("share_youtube_links") { it.shareYoutubeLinks }
        assertEquals(t(R.string.youtube), value(links))
        assertEquals(1, changedRows())
        val lines = resetLines(confirm = true)
        assertEquals(listOf("$links: ${t(R.string.youtube)} → $youtubeMusic"), lines)
        until("the reset") { it.shareYoutubeLinks == d.shareYoutubeLinks }
        assertEquals(0, changedRows())
    }

    @Test fun theLinksLeadToTheirOwnScreens() {
        val source = File("src/main/java/com/prism/music/ui/screens/settings/AccountsSharingPage.kt").readText()
        assertTrue("{ nav.go(Routes.ACCOUNT) }" in source)
        assertTrue("{ nav.go(if (s.isLoggedIn) Routes.LOGIN_ADD else Routes.LOGIN) }" in source)
        assertTrue("{ nav.go(Routes.BRING_HISTORY) }" in source)
        assertTrue("{ LinkHandling.openSettings(context) }" in source)
        for (old in listOf("InterimPage(", "SharingGroup(", "LastFmGroup(")) assertTrue(old, old !in source)
        show(over = { it.copy(cookie = "SAPISID=x", accountName = "Mina") })
        assertEquals(t(R.string.cn_signed_in_as, "Mina"), value(youtubeMusic))
        assertTrue(value(history) == t(R.string.ytlive_connection_off) || value(history) == t(R.string.ytlive_connection_on))
        assertBudgets("signed in")
    }

    /**
     * 1.8.7.6: "Bring your history" moved here from Recommendations & history: it is the last row of Accounts (after
     * "YouTube Music history"), opens its screen, has its search line here and none there, and the old link finds it.
     */
    @Test fun bringYourHistoryIsTheLastRowOfAccounts() {
        show()
        val bring = t(R.string.imp_title)
        val titles = rows().mapNotNull { it.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text }
        assertEquals(titles.indexOf(history) + 1, titles.indexOf(bring))
        assertEquals(titles.indexOf(prismAccount) + 3, titles.indexOf(bring))
        assertEquals(SettingsTags.ROW_LINK, type(bring))
        assertEquals(t(R.string.imp_row_detail), value(bring))
        val nc = navController!!
        compose.runOnUiThread {
            val navigator = nc.navigatorProvider.getNavigator(androidx.navigation.compose.ComposeNavigator::class.java)
            nc.graph.addDestination(
                androidx.navigation.compose.ComposeNavigator.Destination(navigator) { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier) }
                    .apply { route = com.aurix.studio.ui.Routes.BRING_HISTORY },
            )
        }
        tap(bring)
        compose.waitUntil(5_000) { route() == com.aurix.studio.ui.Routes.BRING_HISTORY }
        // Search: one line here, in Accounts; none on Recommendations & history.
        val lines = SettingsIndex.entries.filter { it.title == bring }
        assertEquals(listOf(me), lines.map { it.page })
        assertEquals(accounts, lines.single().group)
        assertTrue(SettingsIndex.search("spotify history").any { it.page == me && it.title == bring })
        assertTrue(SettingsIndex.entries.none { it.page == SettingsPageId.RECOMMENDATIONS_HISTORY && it.title == bring })
        // The old link (library, Bring your history) opens this page at its Accounts group.
        assertEquals(SettingsTarget(me, accounts), SettingsMap.resolve("library", bring))
    }

    /** The old links land, and every line of the page's search names a group the page draws. */
    @Test fun theOldRoutesAndSearch() {
        assertEquals(SettingsTarget(me, "Last.fm"), SettingsMap.resolve("lastfm"))
        assertEquals(SettingsTarget(me), SettingsMap.resolve("spotify"))
        // Sharing and links came from Devices & connections.
        assertEquals(SettingsTarget(me, sharing), SettingsMap.resolve("devices", sharing))

        val mine = SettingsIndex.entries.filter { it.page == me && !it.isPage }
        assertEquals(setOf(accounts, "Last.fm", sharing), mine.map { it.group }.toSet())
        // Legacy Discord settings links land on Accounts & sharing, but no Discord controls or search entries remain.
        assertEquals(SettingsTarget(me), SettingsMap.resolve("discord"))
        assertTrue(mine.none { it.group == t(R.string.discord) })
        // The rows that only explained have no line any more; what they said is words for the row that took it over.
        assertTrue(mine.none { it.title == t(R.string.about_this) })
        assertTrue(SettingsIndex.search("scrobble").any { it.page == me && it.group == "Last.fm" })
        assertTrue(SettingsIndex.search("links you share").any { it.title == links })
        // Search never says "sign in with Spotify" either.
        assertTrue(mine.none { "sign in with spotify" in it.shown.lowercase() || "sign in with spotify" in it.title.lowercase() })
    }

    @Test fun atLargeTextNothingIsCutOff() {
        show(fontScale = 1.5f)
        assertBudgets("large text")
        assertNoTextCutOff("font scale 1.5")
    }

    private fun drawn(name: String, glass: Boolean, over: (AppSettings) -> AppSettings) {
        show(glass = glass, over = over)
        val file = save("accounts-sharing", name)
        assertTrue(file.path, file.length() > 10_000)
        assertBudgets(name)
        assertNoTextCutOff(name)
    }

    @Test @Config(qualifiers = "w360dp-h900dp-xxhdpi") fun drawnLight() = drawn("accounts-light", true) { it.copy(themeMode = ThemeMode.LIGHT) }
    @Test @Config(qualifiers = "w360dp-h900dp-xxhdpi") fun drawnDark() = drawn("accounts-dark", true) { it.copy(themeMode = ThemeMode.DARK) }
    @Test @Config(qualifiers = "w360dp-h900dp-xxhdpi") fun drawnPerformance() = drawn("accounts-performance", false) { it.copy(themeMode = ThemeMode.DARK, performanceMode = true) }

    @Test @Config(qualifiers = "w360dp-h1700dp-xxhdpi") fun drawnSignedIn() {
        drawn("accounts-dark-signed-in", true) { it.copy(themeMode = ThemeMode.DARK, cookie = "SAPISID=x", accountName = "Mina") }
    }

    private companion object {
    }
}
