package com.aurix.studio.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aurix.studio.R
import com.aurix.studio.data.LinkHandling
import com.aurix.studio.data.lastfm.LastFm
import com.aurix.studio.data.prefs.AppSettings
import com.aurix.studio.tr
import com.aurix.studio.ui.LocalNavigator
import com.aurix.studio.ui.Routes
import com.aurix.studio.ui.components.PrismButton
import com.aurix.studio.ui.components.PrismOutlinedButton
import com.aurix.studio.ui.components.PrismTextButton
import com.aurix.studio.ui.components.PrismTextField
import com.aurix.studio.ui.components.rememberResumeCount
import com.aurix.studio.ui.screens.PrismCheck
import com.aurix.studio.ui.screens.SettingEntry
import com.aurix.studio.ui.theme.LocalAppSettings
import com.aurix.studio.ui.theme.LocalContainer
import com.aurix.studio.ui.theme.PrismIcons
import kotlinx.coroutines.launch

private val page = SettingsPageId.ACCOUNTS_SHARING

/** What "Links you share" is called at each of its two stored values (`share_youtube_links`). */
internal fun sharedLinkLabel(youtube: Boolean): String = if (youtube) tr(R.string.youtube) else tr(R.string.youtube_music_2)

/**
 * Settings → Accounts & sharing (1.8.4's map, plan §2.3), built with the kit. This file is the only place for the
 * page: its composable, its lines in Settings' search ([accountsSharingIndex]), its "Reset this page" keys
 * ([accountsSharingLookKeys]), its line on the root ([accountsSharingValue]) and the old group names it answers to
 * ([accountsSharingOldGroups]).
 *
 * Three groups: Accounts (the Prism Account, YouTube Music and its history import), Last.fm, and Sharing and links.
 * Last.fm remains independently connected; Spotify's downloaded-data importer is on Bring your history.
 */
@Composable
fun AccountsSharingPage(bottomPadding: Dp, find: String? = null, showBack: Boolean = true, onSearch: (() -> Unit)? = null) {
    val c = LocalContainer.current
    val s = LocalAppSettings.current
    val nav = LocalNavigator.current
    val context = LocalContext.current
    val d = remember { AppSettings() }
    val reset = ListeningResets()
    val onOff: (Boolean) -> String = { ListeningResets.onOff(it) }

    // Accounts
    val profile by c.account.profile.collectAsState()
    val ytLive by c.imports.youtubeLive.on.collectAsState()

    // Last.fm (its options are kept by the Last.fm client, not in the settings)
    val lastFm = c.lastFm
    val lastFmUser by lastFm.user.collectAsState()
    val lastFmOptions by lastFm.options.collectAsState()
    val lastFmWaiting by lastFm.waiting.collectAsState()
    val lastFmDefault = remember { LastFm.Options() }
    val lastFmOn = lastFm.available && lastFmUser != null
    val scrobbleChanged = lastFmOn && reset.add(tr(R.string.last_fm_scrobbling), lastFmOptions.scrobble, lastFmDefault.scrobble, onOff) {
        lastFm.setOptions(lastFm.options.value.copy(scrobble = it))
    }
    val firstArtistChanged = lastFmOn && reset.add(tr(R.string.first_artist_only), lastFmOptions.firstArtistOnly, lastFmDefault.firstArtistOnly, onOff) {
        lastFm.setOptions(lastFm.options.value.copy(firstArtistOnly = it))
    }
    val loveChanged = lastFmOn && reset.add(tr(R.string.love_when_i_like_a_song), lastFmOptions.loveOnLike, lastFmDefault.loveOnLike, onOff) {
        lastFm.setOptions(lastFm.options.value.copy(loveOnLike = it))
    }

    // Sharing
    val linksChanged = reset.add(tr(R.string.links_you_share), s.shareYoutubeLinks, d.shareYoutubeLinks, { sharedLinkLabel(it) }) { c.settings.setShareYoutubeLinks(it) }
    // Android 12+ asks the listener whether Prism opens music.youtube.com links (an app that isn't YouTube Music can't
    // claim them), so the state is read again whenever Prism comes back from that page.
    val resumed = rememberResumeCount()
    val opensLinks = remember(resumed) { LinkHandling.opensYouTubeMusicLinks(context) }

    SettingsPageScaffold(page.title, bottomPadding, showBack = showBack, onSearch = onSearch, find = find, reset = reset.pageReset()) {
        group(tr(R.string.accounts)) {
            // Each has its own screen; the root's account card is where signing out and switching are.
            LinkRow(tr(R.string.prism_account), value = profile?.name ?: tr(R.string.cn_not_set_up), info = tr(R.string.your_name_and_picture_kept_on)) { nav.go(Routes.ACCOUNT) }
            LinkRow(
                tr(R.string.youtube_music_2),
                value = if (s.isLoggedIn) s.accountName.takeIf { it.isNotBlank() }?.let { tr(R.string.cn_signed_in_as, it) } ?: tr(R.string.signed_in_2) else tr(R.string.tv_not_signed_in),
                info = if (s.isLoggedIn) tr(R.string.cn_youtube_account_info) else tr(R.string.optional_your_library_history_and_recommendation),
            ) { nav.go(if (s.isLoggedIn) Routes.LOGIN_ADD else Routes.LOGIN) }
            // YouTube Music (live): the switch is in Bring your history, next to Takeout, which brings the past.
            LinkRow(
                tr(R.string.cn_youtube_history),
                value = when {
                    !s.isLoggedIn -> tr(R.string.ytlive_connection_signed_out)
                    ytLive -> tr(R.string.ytlive_connection_on)
                    else -> tr(R.string.ytlive_connection_off)
                },
            ) { nav.go(Routes.BRING_HISTORY) }
            // 1.8.7.6: moved here from Recommendations & history, so every account is in one place.
            LinkRow(tr(R.string.imp_title), value = tr(R.string.imp_row_detail), info = tr(R.string.imp_group_info)) { nav.go(Routes.BRING_HISTORY) }
        }

        // Last.fm has its own card and keeps its search key for older settings links.
        group(null, key = LAST_FM) {
            LastFmRows(
                lastFm.available, lastFmUser, lastFmOptions, lastFmWaiting, scrobbleChanged, firstArtistChanged, loveChanged,
                onOptions = { lastFm.setOptions(it) },
                onConnect = { runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(lastFm.authUrl()))) } },
                onDisconnect = { lastFm.signOut() },
            )
        }

        group(tr(R.string.sharing_and_links)) {
            PickCardsRow(
                tr(R.string.links_you_share), listOf(false, true), s.shareYoutubeLinks, { sharedLinkLabel(it) },
                info = tr(R.string.albums_have_no_page_on_youtube), changed = linksChanged, exampleScale = 1f,
                onPick = { c.settings.setShareYoutubeLinks(it) },
            ) { SharedLinkExample(it) }
            LinkRow(
                tr(R.string.open_youtube_music_links_in_prism),
                value = when (opensLinks) {
                    true -> tr(R.string.on_links_you_tap_open_here)
                    false -> tr(R.string.off_turn_on_open_supported_links)
                    null -> tr(R.string.choose_prism_when_a_link_asks)
                },
                info = tr(R.string.android_only_lets_an_app_open), external = true,
            ) { LinkHandling.openSettings(context) }
        }
    }
}

/** A "Links you share" card: the link as it's sent, over where it opens. */
@Composable
private fun SharedLinkExample(youtube: Boolean) {
    Column {
        Text(
            if (youtube) tr(R.string.youtu_be_fj9ruzimczq) else tr(R.string.music_youtube_com_watch_v_fj9ruzimczq),
            Modifier.fillMaxWidth().padding(vertical = 10.dp), style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
        )
        Text(
            if (youtube) tr(R.string.opens_in_youtube) else tr(R.string.opens_in_youtube_music),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---------------------------------------------------------------------------- Last.fm

/**
 * Last.fm's rows (#133, #160), from what the Last.fm client says (so that they're tested without it): in a copy of
 * Prism built without Last.fm, a row that says so; not connected, "Connect Last.fm" (it opens Last.fm's own page in
 * the browser); connected ([user]), scrobbling's switch with who is connected and what waits to be sent, the two
 * options, and Disconnect.
 */
@Composable
internal fun LastFmRows(
    available: Boolean,
    user: String?,
    options: LastFm.Options,
    waiting: Int,
    scrobbleChanged: Boolean,
    firstArtistChanged: Boolean,
    loveChanged: Boolean,
    onOptions: (LastFm.Options) -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
) {
    val about = tr(R.string.sends_what_you_listen_to_scrobbles_all)
    when {
        !available -> LinkRow(LAST_FM, value = tr(R.string.this_copy_of_prism_was_built), enabled = false) {}
        user == null -> LinkRow(LAST_FM, value = tr(R.string.cn_not_connected), info = about, external = true, onClick = onConnect)
        else -> {
            SwitchRow(
                tr(R.string.last_fm_scrobbling), options.scrobble,
                // (The string's own leading space doesn't survive strings.xml: "Connected as mina· 3 waiting" before 1.8.4.)
                value = tr(R.string.connected_as, user) + if (waiting > 0) " " + tr(R.string.waiting_to_send, waiting).trim() else "",
                info = about, changed = scrobbleChanged,
            ) { onOptions(options.copy(scrobble = it)) }
            SwitchRow(
                tr(R.string.first_artist_only), options.firstArtistOnly,
                info = tr(R.string.a_b_c_goes_to_last) + ". " + tr(R.string.last_fm_matches_one_artist_per), changed = firstArtistChanged,
            ) { onOptions(options.copy(firstArtistOnly = it)) }
            SwitchRow(tr(R.string.love_when_i_like_a_song), options.loveOnLike, info = tr(R.string.liking_here_loves_it_on_last), changed = loveChanged) {
                onOptions(options.copy(loveOnLike = it))
            }
            LinkRow(tr(R.string.cn_disconnect_lastfm), info = tr(R.string.stops_scrobbling_and_forgets_the_connection), action = true, onClick = onDisconnect)
        }
    }
}

// ---------------------------------------------------------------------------- The page's other parts

/** The root's line for Accounts & sharing. */
fun accountsSharingValue(s: AppSettings, dark: Boolean): String = tr(R.string.root_accounts_short)

/** The look settings "Reset this page" puts back: none (accounts aren't part of a look; the page resets its rows itself). */
val accountsSharingLookKeys: List<String> = emptyList()

/**
 * Old group titles → this page's groups. The former "Other services" heading now opens the remaining Last.fm card.
 */
val accountsSharingOldGroups: Map<String, String> by lazy {
    mapOf(
        tr(R.string.cn_other_services) to LAST_FM,
        // "Bring your history" is a row of Accounts since 1.8.7.6 (its old link comes here).
        tr(R.string.imp_title) to tr(R.string.accounts),
    )
}

/** The page's lines in Settings' search (each names the group it is drawn in). */
val accountsSharingIndex: List<SettingEntry> by lazy {
    val accounts = tr(R.string.accounts)
    val sharing = tr(R.string.sharing_and_links)
    listOf(
        SettingEntry(page, accounts, tr(R.string.prism_account), tr(R.string.profile_name_picture_photo_local_on)),
        SettingEntry(page, accounts, tr(R.string.youtube_music_2), tr(R.string.cn_youtube_keywords), shown = tr(R.string.sign_in_to_youtube_music)),
        SettingEntry(page, accounts, tr(R.string.cn_youtube_history), tr(R.string.cn_youtube_history_keywords)),
        SettingEntry(page, accounts, tr(R.string.imp_title), tr(R.string.imp_keywords)),
        SettingEntry(page, LAST_FM, tr(R.string.connect_last_fm), tr(R.string.lastfm_last_fm_scrobble_scrobbling_account)),
        SettingEntry(page, LAST_FM, tr(R.string.last_fm_scrobbling), tr(R.string.lastfm_last_fm_scrobble) + " " + tr(R.string.lastfm_scrobble_send_plays) + " " + tr(R.string.scrobble)),
        SettingEntry(page, LAST_FM, tr(R.string.first_artist_only), tr(R.string.lastfm_featured_artists_main_artist)),
        SettingEntry(page, LAST_FM, tr(R.string.love_when_i_like_a_song), tr(R.string.lastfm_love_like_heart)),
        SettingEntry(page, LAST_FM, tr(R.string.cn_disconnect_lastfm), tr(R.string.lastfm_sign_out)),
        SettingEntry(page, sharing, sharing, tr(R.string.share_link)),
        SettingEntry(page, sharing, tr(R.string.links_you_share), tr(R.string.share_link_youtube_youtu_be_youtube)),
        SettingEntry(page, sharing, tr(R.string.open_youtube_music_links_in_prism), tr(R.string.open_by_default_supported_links_music)),
    )
}
