package com.aurix.studio.ui.tour

import com.aurix.studio.R
import com.aurix.studio.tr
import android.content.Context
import androidx.compose.ui.graphics.vector.ImageVector
import com.aurix.studio.BuildConfig
import com.aurix.studio.ui.Routes
import com.aurix.studio.ui.screens.settings.SettingsPageId
import com.aurix.studio.ui.theme.AurixIcons

/**
 * The Guide's eight topics (1.8.8, plan-tour.md §3 D), in the order the Guide lists them. Every card has one
 * ([TourStep.topic]); within a topic the newest cards come first.
 */
enum class TourTopic(val icon: ImageVector) {
    PLAYING(AurixIcons.Play),
    VIDEO(AurixIcons.Video),
    LYRICS(AurixIcons.Lyrics),
    LIBRARY(AurixIcons.Library),
    FINDING(AurixIcons.Search),
    SOUND(AurixIcons.Equalizer),
    LOOKS(AurixIcons.Palette),
    DEVICES(AurixIcons.Cast),
    ;

    val title: String get() = tr(
        when (this) {
            PLAYING -> R.string.guide_topic_playing
            VIDEO -> R.string.video
            LYRICS -> R.string.guide_topic_lyrics
            LIBRARY -> R.string.guide_topic_library
            FINDING -> R.string.guide_topic_finding
            SOUND -> R.string.guide_topic_sound
            LOOKS -> R.string.guide_topic_looks
            DEVICES -> R.string.guide_topic_devices
        },
    )

    /** One line under the topic's name: what's in it. */
    val line: String get() = tr(
        when (this) {
            PLAYING -> R.string.guide_topic_playing_line
            VIDEO -> R.string.mode_video_info
            LYRICS -> R.string.guide_topic_lyrics_line
            LIBRARY -> R.string.guide_topic_library_line
            FINDING -> R.string.guide_topic_finding_line
            SOUND -> R.string.guide_topic_sound_line
            LOOKS -> R.string.guide_topic_looks_line
            DEVICES -> R.string.guide_topic_devices_line
        },
    )

    /** Its cards, newest first (the order of [Tour.steps] within a release). */
    val cards: List<TourStep> get() = Tour.steps.filter { it.topic == this }.sortedByDescending { it.since }
}

/**
 * What's new's "Show me" with the coach (1.8.8): the place opens with the hole on [anchor] and [caption] beside it; the
 * step is done when [done] says so (never, by default: the person looks, then taps "Back to what's new").
 * [openPlayer] (1.8.9): the control is in the player, which opens over the place (nothing playing: no player, and the
 * card's text says where it is).
 */
class ShowMeCoach(val anchor: TourAnchor, val caption: String, val done: (TourState) -> Boolean = { false }, val openPlayer: Boolean = false)

/**
 * One page of Prism's tour.
 *
 * [since] is the versionCode of the release the feature (or its current look) came in. Someone updating sees the
 * newest release's steps, with the older ones they skipped folded into one line that opens the Guide
 * ([whatsNewPlan]); every step is in the Guide under its [topic]. To introduce a later release's features: add at most
 * two steps with that release's versionCode (the headline, with a [coach] target, and "Also new"; `TourTest` holds
 * releases from 1.8.8 on to it), and keep the older steps true to the app (the Guide still shows them).
 */
data class TourStep(
    val since: Int,
    val icon: ImageVector,
    val title: String,
    val body: String,
    val points: List<String> = emptyList(),
    /** Small icons beside the big one, for what the step covers. */
    val extras: List<ImageVector> = emptyList(),
    /** "Show me": where it opens (the tour steps aside, with a chip back to the next card; the Guide has it too). */
    val showMe: String? = null,
    val kind: Kind = Kind.PLAIN,
    /**
     * 1.8.7.6 (plan-1.8.7.6 §4.1 S6, D5): the card ends with one line asking to support Prism, shown once per release and
     * never with "I've supported Prism" on ([com.aurix.studio.ui.support.SupportWhatsNewLine]). Only on the last card of
     * a release's cards (`TourTest`).
     */
    val support: Boolean = false,
    /** The Guide's topic it is listed under (1.8.8). Every card has one (`TourTest`). */
    val topic: TourTopic? = null,
    /** "Show me" with the coach's hole on the exact control (1.8.8); without, Show me only opens [showMe]. */
    val coach: ShowMeCoach? = null,
) {
    enum class Kind { PLAIN, NOTIFICATIONS }
}

object Tour {
    /** Prism 1.7 (build 39): the redesign and its features. Everyone, new or updating, sees all of these once. */
    private const val V1_7 = 39
    /** Prism 1.7.2 (build 41): color, and the smaller things that came with it. */
    private const val V1_7_2 = 41
    private const val V1_7_3 = 42
    /** Prism 1.7.4 (build 43): the player, your way, and a faster Prism. */
    private const val V1_7_4 = 43
    /** Prism 1.7.5 (build 44): lyrics, your way. */
    private const val V1_7_5 = 44
    /** Prism 1.7.6 (build 45): Home, Library and Search, your way. */
    private const val V1_7_6 = 45
    /** Prism 1.7.7 (build 46): shapes, icons, type and widgets, and what you asked for. */
    private const val V1_7_7 = 46
    /** Prism 1.7.8 (build 48): sound, your way; Sing simpler; Classic Prism; your requests. */
    private const val V1_7_8 = 48
    /** Prism 1.7.9 (build 49): Prism in 31 languages; your requests. */
    private const val V1_7_9 = 49
/** Prism 1.7.9.2 (build 51): your requests, each an option. */
private const val V1_7_9_2 = 51
/** Prism 1.8.0 (build 53): Prism TV, Settings made clearer, the player and lyrics in parts. */
private const val V1_8_0 = 53
/** Prism 1.8.1 (build 55): your history brought in, History & Replay, your requests. */
private const val V1_8_1 = 55
/** Prism 1.8.2 (build 57): the lock screen player. */
private const val V1_8_2 = 57
/** Prism 1.8.3 (build 59): your library, smarter. */
private const val V1_8_3 = 59
/** Prism 1.8.4 (build 61): Settings, made simple, and your requests. */
private const val V1_8_4 = 61
/** Prism 1.8.5 (build 63): Replay & Rewind 2026. */
private const val V1_8_5 = 63
private const val V1_8_6 = 64
private const val V1_8_7 = 65
/** Prism 1.8.7.5 (build 66): fixes. */
private const val V1_8_7_5 = 66
/** Prism 1.8.7.6 (build 67): the small things. */
private const val V1_8_7_6 = 67
/** Prism 1.8.8 (build 68): Mix, and the tour redone. The first release under the two-card rule. */
const val V1_8_8 = 68
/** Prism 1.8.8.5 (build 70; 69 went to the 1.8.8.1 fix): your queue, your way, and a tidier Library. */
const val V1_8_8_5 = 70
/** Prism 1.8.9 (build 71): lyrics, from everyone (sync them yourself, share them to LRCLIB). */
const val V1_8_9 = 71
/** Aurix.Studio 1.9.0 (build 72): the AI DJ's decks, mashups, the AI Equalizer. */
const val V1_9_0 = 72
/** Aurix.Studio 1.10.0 (build 73): the video side. */
const val V1_10_0 = 73

    /**
     * 1.8.8's headline card (`tour_188_mix_*`) is worded from what Mix ships (2026-11-22, in all languages). Its Show me
     * opens Playback with the hole on the Crossfade row (now a pick with Automix; the row still carries
     * [TourAnchor.CROSSFADE]); WhatsNewShowMeAppTest sees it on a device once the build is 1.8.8. `TourTest` fails if
     * this is true at 1.8.8.
     */
    const val MIX_HEADLINE_PLACEHOLDER = false

    /** The release each versionCode with cards is called by (the Guide's "Since 1.8.3"). */
    val versionNames: Map<Int, String> = mapOf(
        V1_7 to "1.7", V1_7_2 to "1.7.2", V1_7_3 to "1.7.3", V1_7_4 to "1.7.4", V1_7_5 to "1.7.5", V1_7_6 to "1.7.6",
        V1_7_7 to "1.7.7", V1_7_8 to "1.7.8", V1_7_9 to "1.7.9", V1_7_9_2 to "1.7.9.2", V1_8_0 to "1.8.0", V1_8_1 to "1.8.1",
        V1_8_2 to "1.8.2", V1_8_3 to "1.8.3", V1_8_4 to "1.8.4", V1_8_5 to "1.8.5", V1_8_6 to "1.8.6", V1_8_7 to "1.8.7",
        V1_8_7_5 to "1.8.7.5", V1_8_7_6 to "1.8.7.6", V1_8_8 to "1.8.8", V1_8_8_5 to "1.8.8.5", V1_8_9 to "1.8.9", V1_9_0 to "1.9.0", V1_10_0 to "1.10.0",
    )

    /**
     * Every step, in the order they're shown, including those of the release being built: a step dated after this
     * build stays out of [steps] (it could never be marked seen) until the versionCode reaches it.
     */
    val allSteps: List<TourStep> = listOf(
        TourStep(
            V1_10_0, AurixIcons.Video, tr(R.string.tour_110_title),
            tr(R.string.tour_110_body),
            listOf(tr(R.string.tour_110_phone), tr(R.string.tour_110_youtube), tr(R.string.tour_110_while)),
            listOf(AurixIcons.PlayCircle, AurixIcons.Folder),
            showMe = Routes.HOME,
            topic = TourTopic.VIDEO,
            coach = ShowMeCoach(TourAnchor.VIDEO_KEY, tr(R.string.tour_110_coach)),
        ),
        TourStep(
            V1_10_0, AurixIcons.StarFilled, tr(R.string.also_new),
            tr(R.string.smaller_things_that_make_aurix_yours),
            listOf(tr(R.string.tour_110_because), tr(R.string.tour_110_playlists), tr(R.string.tour_110_dj), tr(R.string.tour_110_menus)),
            listOf(AurixIcons.Turntable, AurixIcons.PlaylistPlay),
            topic = TourTopic.FINDING,
        ),
        TourStep(
            V1_9_0, AurixIcons.Turntable, tr(R.string.dj_screen_title),
            tr(R.string.let_aurix_mix_your_music_songs),
            listOf(tr(R.string.tour_190_decks), tr(R.string.tour_190_mashup), tr(R.string.tour_190_equalizer)),
            listOf(AurixIcons.Equalizer, AurixIcons.Shuffle),
            showMe = Routes.HOME,
            topic = TourTopic.PLAYING,
            coach = ShowMeCoach(TourAnchor.DJ_TAB, tr(R.string.first_steps_dj)),
        ),
        TourStep(
            V1_7, AurixIcons.Home, tr(R.string.home),
            tr(R.string.your_starting_point_made_from_what),
            listOf(
                tr(R.string.quick_picks_songs_around_the_artists),
                tr(R.string.made_for_you_daily_mixes_your),
                tr(R.string.the_grid_button_at_the_top),
                tr(R.string.continue_picks_up_the_album_you),
            ),
            listOf(AurixIcons.StarFilled, AurixIcons.Customize),
            topic = TourTopic.FINDING,
        ),
        TourStep(
            V1_7, AurixIcons.PlayCircle, tr(R.string.the_player),
            tr(R.string.tap_the_mini_player_or_swipe),
            listOf(
                tr(R.string.best_part_jumps_to_where_listeners),
                tr(R.string.double_tap_the_cover_s_sides),
                tr(R.string.hold_previous_or_next_to_seek),
                tr(R.string.has_the_sleep_timer_stats_downloads),
            ),
            listOf(AurixIcons.Flame, AurixIcons.Moon),
            topic = TourTopic.PLAYING,
        ),
        TourStep(
            V1_7, AurixIcons.Lyrics, tr(R.string.lyrics),
            tr(R.string.open_them_from_the_button_under),
            listOf(
                tr(R.string.tap_a_line_to_jump_there),
                tr(R.string.their_source_is_at_the_bottom),
                tr(R.string.translate_them_or_read_other_scripts),
            ),
            listOf(AurixIcons.Translate, AurixIcons.Romanize),
            topic = TourTopic.LYRICS,
        ),
        TourStep(
            // Simpler in 1.7.8: one button.
            V1_7_8, AurixIcons.Mic, tr(R.string.sing),
            tr(R.string.karaoke_with_the_song_s_own),
            listOf(
                tr(R.string.with_the_lyrics_open_tap_the),
                tr(R.string.hold_it_and_slide_for_how),
                tr(R.string.move_the_key_up_or_down),
            ),
            topic = TourTopic.LYRICS,
        ),
        TourStep(
            V1_7, AurixIcons.Equalizer, tr(R.string.dj_mode_and_crossfade),
            tr(R.string.let_aurix_mix_your_music_songs),
            listOf(
                tr(R.string.in_the_queue_tap_dj_then),
                tr(R.string.long_press_an_album_or_playlist),
                tr(R.string.crossfade_settings_playback_sound_blends_any),
            ),
            listOf(AurixIcons.Queue, AurixIcons.Shuffle),
            topic = TourTopic.PLAYING,
        ),
        TourStep(
            V1_7, AurixIcons.StarFilled, tr(R.string.made_for_you),
            tr(R.string.mixes_made_on_your_phone_from),
            listOf(
                tr(R.string.daily_mixes_group_the_artists_you),
                tr(R.string.release_radar_finds_new_music_from),
                tr(R.string.made_for_you_also_has_mixes),
                tr(R.string.when_the_queue_ends_aurix_s),
                tr(R.string.tap_shuffle_twice_on_a_playlist),
                tr(R.string.not_for_me_and_leave_out),
            ),
            listOf(AurixIcons.SmartShuffle, AurixIcons.Block),
            topic = TourTopic.FINDING,
        ),
        TourStep(
            V1_7, AurixIcons.Search, tr(R.string.search_and_recognize),
            tr(R.string.find_anything_in_aurix_music_or),
            listOf(
                tr(R.string.filters_for_songs_videos_albums_artists),
                tr(R.string.on_this_phone_searches_your_own),
                tr(R.string.the_waveform_button_in_the_search),
                tr(R.string.add_the_recognize_widget_or_quick),
            ),
            listOf(AurixIcons.Recognize),
            topic = TourTopic.FINDING,
        ),
        TourStep(
            V1_7, AurixIcons.LibraryFilled, tr(R.string.your_library),
            tr(R.string.everything_you_keep_with_or_without),
            listOf(
                tr(R.string.liked_songs_downloads_and_the_music),
                tr(R.string.make_playlists_and_save_albums_without),
                tr(R.string.blend_makes_a_playlist_of_two),
                tr(R.string.listen_together_plays_in_step_with),
            ),
            listOf(AurixIcons.Blend, AurixIcons.Groups),
            topic = TourTopic.LIBRARY,
        ),
        TourStep(
            V1_7, AurixIcons.Cast, tr(R.string.aurix_connect),
            tr(R.string.music_beyond_your_phone),
            listOf(
                tr(R.string.play_on_speakers_tvs_and_chromecasts),
                tr(R.string.control_aurix_from_a_browser_on),
                tr(R.string.hand_what_s_playing_to_another),
            ),
            listOf(AurixIcons.Tv, AurixIcons.Handoff),
            showMe = Routes.settings("connect"),
            topic = TourTopic.DEVICES,
        ),
        TourStep(
            V1_7, AurixIcons.Palette, tr(R.string.make_it_yours),
            tr(R.string.aurix_takes_its_color_from_what),
            listOf(
                tr(R.string.appearance_the_spectrum_s_colors_or),
                tr(R.string.layout_the_tab_bar_your_tabs),
                tr(R.string.player_its_background_the_cover_and),
                tr(R.string.search_settings_from_the_box_at),
            ),
            listOf(AurixIcons.Customize, AurixIcons.Settings),
            showMe = Routes.settings("appearance"),
            topic = TourTopic.LOOKS,
        ),
        TourStep(
            V1_7_2, AurixIcons.Palette, tr(R.string.color_your_way),
            tr(R.string.settings_customize_aurix_color_every_choice),
            listOf(
                tr(R.string.the_light_12_presets_white_black),
                tr(R.string.your_accent_any_color_from_a),
                tr(R.string.the_page_background_plain_tinted_with),
                tr(R.string.each_group_says_everything_it_changes),
            ),
            listOf(AurixIcons.Customize),
            showMe = Routes.settings("color"),
            topic = TourTopic.LOOKS,
        ),
        TourStep(
            V1_7_2, AurixIcons.LibraryFilled, tr(R.string.also_new),
            tr(R.string.smaller_things_that_make_aurix_yours),
            listOf(
                tr(R.string.hold_aurix_s_icon_for_search),
                tr(R.string.library_pick_its_tiles_or_put),
                tr(R.string.pin_aurix_playlists_to_home_customize),
                tr(R.string.song_credits_in_any_song_s),
                tr(R.string.see_which_downloads_failed_and_why),
            ),
            listOf(AurixIcons.Edit),
            topic = TourTopic.LIBRARY,
        ),
        TourStep(
            V1_7_3, AurixIcons.Looks, tr(R.string.looks),
            tr(R.string.settings_customize_aurix_looks_your_whole),
            listOf(
                tr(R.string.try_aurix_s_own_vibes),
                tr(R.string.save_yours_update_it_when_you),
                tr(R.string.more_in_the_vibe_crate),
                tr(R.string.one_look_by_day_and_another),
                tr(R.string.every_look_page_shows_home_the),
                tr(R.string.customize_by_tapping_hold_the_settings),
            ),
            listOf(AurixIcons.Sun, AurixIcons.Moon, AurixIcons.Undo),
            showMe = Routes.settings("looks"),
            topic = TourTopic.LOOKS,
        ),
        TourStep(
            V1_7_4, AurixIcons.PlayCircle, tr(R.string.the_player_your_way),
            tr(R.string.settings_customize_aurix_player_or_player),
            listOf(
                tr(R.string.layouts_standard_a_big_cover_lyrics),
                tr(R.string.a_visualizer_if_you_d_like),
                tr(R.string.pick_the_buttons_under_the_controls),
                tr(R.string.put_the_lyric_line_progress_bar),
                tr(R.string.a_waveform_progress_bar_its_color),
                tr(R.string.choose_what_swipes_a_double_tap),
            ),
            listOf(AurixIcons.Turntable, AurixIcons.Customize),
            showMe = Routes.settings("player"),
            topic = TourTopic.PLAYING,
        ),
        TourStep(
            V1_7_4, AurixIcons.Speed, tr(R.string.faster),
            tr(R.string.aurix_scrolls_searches_and_opens_the),
            listOf(
                tr(R.string.aurix_tells_android_which_of_its),
                tr(R.string.less_work_while_lists_scroll_while),
                tr(R.string.if_something_still_stutters_settings_backup),
            ),
            topic = TourTopic.PLAYING,
        ),
        TourStep(
            V1_7_5, AurixIcons.Lyrics, tr(R.string.lyrics_your_way),
            tr(R.string.settings_customize_aurix_lyrics_how_your),
            listOf(
                tr(R.string.six_styles_aurix_classic_karaoke_bold),
                tr(R.string.the_sung_line_and_the_others),
                tr(R.string.weight_line_spacing_how_dim_the),
                tr(R.string.the_sung_line_near_the_top),
                tr(R.string.translations_over_or_under_each_line),
                tr(R.string.a_background_of_their_own_plain),
            ),
            listOf(AurixIcons.Lyrics, AurixIcons.Palette),
            showMe = Routes.settings("lyrics_look"),
            topic = TourTopic.LYRICS,
        ),
        TourStep(
            V1_7_5, AurixIcons.History, tr(R.string.also_new),
            tr(R.string.a_few_things_you_asked_for),
            listOf(
                tr(R.string.library_history_what_you_played_by),
                tr(R.string.liked_a_song_and_its_video),
                tr(R.string.aurix_s_own_volume_apart_from),
                tr(R.string.hide_the_status_bar_customize_aurix),
                tr(R.string.settings_pages_are_tidier_tap_beside),
                tr(R.string.library_s_tiles_the_edit_button),
            ),
            listOf(AurixIcons.History, AurixIcons.HeartFilled),
            topic = TourTopic.LIBRARY,
        ),
        TourStep(
            V1_7_6, AurixIcons.Home, tr(R.string.home_your_way),
            tr(R.string.customize_home_the_button_at_the),
            listOf(
                tr(R.string.hold_any_album_playlist_artist_or),
                tr(R.string.sections_from_your_own_listening_liked),
                tr(R.string.rename_any_section_leave_youtube_music),
                tr(R.string.the_top_of_home_the_greeting),
                tr(R.string.home_shows_at_once_when_aurix),
            ),
            listOf(AurixIcons.Home, AurixIcons.Pin),
            showMe = Routes.CATALOGUE,
            topic = TourTopic.FINDING,
        ),
        TourStep(
            V1_7_6, AurixIcons.Library, tr(R.string.library_and_tabs_your_way),
            tr(R.string.folders_pins_and_tabs_of_your),
            listOf(
                tr(R.string.hold_a_playlist_move_to_a),
                tr(R.string.playlists_albums_and_artists_each_a),
                tr(R.string.make_a_cover_for_a_playlist),
                tr(R.string.keep_youtube_playlists_and_copy_them),
                tr(R.string.tabs_downloads_liked_songs_or_podcasts),
            ),
            listOf(AurixIcons.Folder, AurixIcons.Library),
            showMe = Routes.settings("interface"),
            topic = TourTopic.LIBRARY,
        ),
        TourStep(
            V1_7_6, AurixIcons.Search, tr(R.string.search_redesigned),
            tr(R.string.search_starts_from_your_music),
            listOf(
                tr(R.string.type_a_line_of_a_song),
                tr(R.string.what_you_opened_lately_your_artists),
                tr(R.string.artists_and_songs_with_their_pictures),
                tr(R.string.results_already_in_your_library_right),
            ),
            listOf(AurixIcons.Search, AurixIcons.Recognize),
            showMe = Routes.SEARCH,
            topic = TourTopic.FINDING,
        ),
        TourStep(
            V1_7_6, AurixIcons.Settings, tr(R.string.settings_easier_to_find),
            tr(R.string.settings_are_sorted_by_what_they),
            listOf(
                tr(R.string.everything_about_how_aurix_looks_is),
                tr(R.string.gestures_and_buttons_in_controls_gestures),
                tr(R.string.every_mobile_data_choice_on_one),
                tr(R.string.android_auto_speakers_and_last),
                tr(R.string.performance_mode_at_the_top_for),
            ),
            listOf(AurixIcons.Settings, AurixIcons.Speed),
            showMe = Routes.SETTINGS,
            topic = TourTopic.LOOKS,
        ),
        TourStep(
            V1_7_7, AurixIcons.Category, tr(R.string.shapes_icons_and_type),
            tr(R.string.make_the_pieces_of_aurix_yours),
            listOf(
                tr(R.string.covers_as_circles_squircles_flowers_arches),
                tr(R.string.corners_on_a_slider_and_pill),
                tr(R.string.icons_in_outline_duotone_or_filled),
                tr(R.string.bolder_or_lighter_text_wider_spacing),
                tr(R.string.each_home_screen_widget_with_its),
            ),
            listOf(AurixIcons.Category, AurixIcons.Signature),
            showMe = Routes.settings("icons"),
            topic = TourTopic.LOOKS,
        ),
        TourStep(
            V1_7_7, AurixIcons.QueueMusic, tr(R.string.also_new),
            tr(R.string.from_your_requests),
            listOf(
                tr(R.string.rearrange_your_playlists_songs_rearrange_songs),
                tr(R.string.swipe_a_song_out_of_the),
                tr(R.string.the_light_from_the_playing_cover),
                tr(R.string.ribbons_a_progress_bar_with_strands),
                tr(R.string.a_bold_title_on_the_player),
            ),
            listOf(AurixIcons.SwapVertical, AurixIcons.Palette),
            topic = TourTopic.LOOKS,
        ),
        TourStep(
            V1_7_8, AurixIcons.Equalizer, tr(R.string.sound_your_way),
            tr(R.string.settings_playback_sound),
            listOf(
                tr(R.string.speed_pitch_slowed_sped_up_or),
                tr(R.string.how_songs_cross_in_a_crossfade),
                tr(R.string.normalize_volume_s_level_and_albums),
                tr(R.string.your_own_equalizer_presets_shared_as),
                tr(R.string.fades_for_the_sleep_timer_and),
            ),
            listOf(AurixIcons.Speed, AurixIcons.Equalizer),
            showMe = Routes.settings("sound"),
            topic = TourTopic.SOUND,
        ),
        TourStep(
            V1_7_8, AurixIcons.QueueMusic, tr(R.string.also_new),
            tr(R.string.from_your_requests),
            listOf(
                tr(R.string.last_fm_scrobbling_devices_connections_and),
                tr(R.string.pick_several_songs_in_the_queue),
                tr(R.string.choose_what_goes_in_a_backup),
                tr(R.string.swipe_up_on_the_player_for),
                tr(R.string.lyrics_into_your_m4a_files_and),
            ),
            listOf(AurixIcons.Queue, AurixIcons.Calendar),
            topic = TourTopic.PLAYING,
        ),
        TourStep(
            V1_7_9, AurixIcons.Globe, tr(R.string.tour_179_language),
            tr(R.string.tour_179_language_body),
            listOf(tr(R.string.tour_179_language_youtube)),
            showMe = Routes.settings("language"),
            topic = TourTopic.LOOKS,
        ),
        TourStep(
            V1_7_9, AurixIcons.QueueMusic, tr(R.string.also_new),
            tr(R.string.from_your_requests),
            listOf(
                tr(R.string.tour_179_versions),
                tr(R.string.tour_179_playlists),
                tr(R.string.search_in_local_files),
                tr(R.string.tour_179_lyrics_button, tr(R.string.sing)),
                tr(R.string.tour_179_widget),
            ),
            listOf(AurixIcons.Lyrics, AurixIcons.Palette),
            topic = TourTopic.PLAYING,
        ),
        TourStep(
            V1_7_9_2, AurixIcons.QueueMusic, tr(R.string.also_new),
            tr(R.string.from_your_requests),
            listOf(
                tr(R.string.tour_1792_search_chips),
                tr(R.string.tour_1792_small_player),
                tr(R.string.tour_1792_slide),
                tr(R.string.tour_1792_gestures),
                tr(R.string.tour_1792_colors),
            ),
            listOf(AurixIcons.Search, AurixIcons.Palette),
            topic = TourTopic.PLAYING,
        ),
        TourStep(
            V1_8_0, AurixIcons.Tv, tr(R.string.tour_180_tv),
            tr(R.string.tour_180_tv_body),
            listOfNotNull(
                tr(R.string.tour_180_tv_phone),
                com.aurix.studio.connect.TvInstall.DOWNLOADER_CODE.takeIf { it.isNotBlank() }?.let { tr(R.string.tour_180_tv_get, it) },
                tr(R.string.tour_180_tv_big),
            ),
            listOf(AurixIcons.Tv, AurixIcons.Handoff),
            showMe = Routes.settings("connect"),
            topic = TourTopic.DEVICES,
        ),
        TourStep(
            V1_8_0, AurixIcons.Settings, tr(R.string.tour_180_settings),
            tr(R.string.tour_180_settings_body),
            listOf(
                tr(R.string.tour_180_settings_merged),
                tr(R.string.tour_180_settings_search),
                tr(R.string.tour_180_settings_tablet),
            ),
            listOf(AurixIcons.Settings, AurixIcons.Search),
            showMe = Routes.settings("sound"),
            topic = TourTopic.LOOKS,
        ),
        TourStep(
            V1_8_0, AurixIcons.PlayCircle, tr(R.string.tour_180_player),
            tr(R.string.tour_180_player_body),
            listOf(tr(R.string.tour_180_player_parts), tr(R.string.tour_180_player_menu)),
            listOf(AurixIcons.PlayCircle, AurixIcons.Edit),
            showMe = Routes.settings("player"),
            topic = TourTopic.PLAYING,
        ),
        TourStep(
            V1_8_0, AurixIcons.Lyrics, tr(R.string.tour_180_lyrics),
            tr(R.string.tour_180_lyrics_body),
            listOf(tr(R.string.tour_180_lyrics_start), tr(R.string.tour_180_lyrics_smooth)),
            listOf(AurixIcons.Lyrics, AurixIcons.Palette),
            showMe = Routes.settings("lyrics_look"),
            topic = TourTopic.LYRICS,
        ),
        TourStep(
            V1_8_0, AurixIcons.QueueMusic, tr(R.string.also_new),
            tr(R.string.from_your_requests),
            listOf(
                tr(R.string.tour_180_desk),
                tr(R.string.tour_180_crossfade),
                tr(R.string.tour_180_silence),
                tr(R.string.tour_180_normalize),
                tr(R.string.tour_180_size),
            ),
            listOf(AurixIcons.Moon, AurixIcons.Equalizer),
            topic = TourTopic.SOUND,
        ),
        TourStep(
            V1_8_1, AurixIcons.History, tr(R.string.tour_181_history),
            tr(R.string.tour_181_history_body),
            listOf(
                tr(R.string.tour_181_history_others),
            ),
            listOf(AurixIcons.Download, AurixIcons.Stats),
            showMe = Routes.BRING_HISTORY,
            topic = TourTopic.LIBRARY,
        ),
        TourStep(
            // Opens Recommendations & history at its History group (pause, what counts as a play).
            V1_8_1, AurixIcons.Stats, tr(R.string.tour_181_replay),
            tr(R.string.tour_181_replay_body),
            listOf(
                tr(R.string.tour_181_replay_pause),
                tr(R.string.tour_181_replay_counts),
            ),
            listOf(AurixIcons.Pause, AurixIcons.History),
            showMe = Routes.settings("library", find = tr(R.string.hist_title)),
            topic = TourTopic.LIBRARY,
        ),
        TourStep(
            V1_8_1, AurixIcons.Palette, tr(R.string.tour_181_yours),
            tr(R.string.tour_181_yours_body),
            listOf(
                tr(R.string.tour_181_yours_cover),
                tr(R.string.tour_181_yours_explicit),
                tr(R.string.tour_181_yours_white),
                tr(R.string.tour_181_yours_fonts),
                tr(R.string.tour_181_yours_artists),
            ),
            listOf(AurixIcons.Photo, AurixIcons.Signature),
            showMe = Routes.settings("appearance"),
            topic = TourTopic.LOOKS,
        ),
        TourStep(
            V1_8_1, AurixIcons.QueueMusic, tr(R.string.also_new),
            tr(R.string.from_your_requests),
            listOf(
                tr(R.string.tour_181_files),
                tr(R.string.tour_181_crossfade),
                tr(R.string.tour_181_auto),
                tr(R.string.tour_181_tv),
            ),
            listOf(AurixIcons.Car, AurixIcons.Tv),
            topic = TourTopic.DEVICES,
        ),
        TourStep(
            V1_8_2, AurixIcons.Lock, tr(R.string.tour_182_lock_title),
            tr(R.string.tour_182_lock_body),
            listOf(tr(R.string.tour_182_lock_point_1), tr(R.string.tour_182_lock_point_2), tr(R.string.tour_182_lock_point_3)),
            showMe = Routes.settings("player", find = tr(R.string.lock_screen_title)),
            topic = TourTopic.PLAYING,
        ),
        TourStep(
            V1_8_2, AurixIcons.Radio, tr(R.string.tour_182_discover_title),
            tr(R.string.tour_182_discover_body),
            listOf(
                tr(R.string.tour_182_discover_new),
                tr(R.string.tour_182_discover_deep),
                tr(R.string.tour_182_discover_day),
                tr(R.string.tour_182_discover_tune),
            ),
            showMe = Routes.settings("library", find = tr(R.string.tune_radios)),
            topic = TourTopic.FINDING,
        ),
        TourStep(
            V1_8_2, AurixIcons.QueueMusic, tr(R.string.also_new),
            tr(R.string.from_your_requests),
            listOf(
                tr(R.string.tour_182_also_shows),
                tr(R.string.tour_182_also_offline),
                tr(R.string.tour_182_also_pages),
                tr(R.string.tour_182_also_files),
                tr(R.string.tour_182_also_crossfade),
            ),
            topic = TourTopic.LIBRARY,
        ),
        TourStep(
            V1_8_3, AurixIcons.SmartShuffle, tr(R.string.tour_183_smart_title),
            tr(R.string.tour_183_smart_body),
            listOf(tr(R.string.tour_183_smart_point_1), tr(R.string.tour_183_smart_point_2), tr(R.string.tour_183_smart_point_3)),
            showMe = Routes.LIBRARY,
            topic = TourTopic.LIBRARY,
        ),
        TourStep(
            V1_8_3, AurixIcons.Tag, tr(R.string.tour_183_tags_title),
            tr(R.string.tour_183_tags_body),
            listOf(tr(R.string.tour_183_tags_point_1), tr(R.string.tour_183_tags_point_2), tr(R.string.tour_183_tags_point_3)),
            topic = TourTopic.LIBRARY,
        ),
        TourStep(
            V1_8_3, AurixIcons.CheckCircle, tr(R.string.tour_183_select_title),
            tr(R.string.tour_183_select_body),
            listOf(tr(R.string.tour_183_select_point_1), tr(R.string.tour_183_select_point_2)),
            topic = TourTopic.LIBRARY,
        ),
        TourStep(
            V1_8_3, AurixIcons.Search, tr(R.string.tour_183_search_title),
            tr(R.string.tour_183_search_body),
            listOf(tr(R.string.tour_183_search_point_1), tr(R.string.tour_183_search_point_2), tr(R.string.tour_183_search_point_3)),
            showMe = Routes.librarySearch(),
            topic = TourTopic.LIBRARY,
        ),
        TourStep(
            V1_8_3, AurixIcons.QueueMusic, tr(R.string.also_new),
            tr(R.string.from_your_requests),
            listOf(
                tr(R.string.tour_183_also_file),
                tr(R.string.tour_183_also_duplicates),
                tr(R.string.tour_183_also_songs_from),
                tr(R.string.tour_183_also_lock),
                tr(R.string.tour_183_also_uploads),
            ),
            topic = TourTopic.LIBRARY,
        ),
        TourStep(
            // Opens Settings' new first page (plan §5).
            V1_8_4, AurixIcons.Settings, tr(R.string.tour_184_settings_title),
            tr(R.string.tour_184_settings_body),
            listOf(
                tr(R.string.tour_184_settings_point_1),
                tr(R.string.tour_184_settings_point_2),
                tr(R.string.tour_184_settings_point_3),
                tr(R.string.tour_184_settings_point_4),
                tr(R.string.tour_184_settings_point_5),
            ),
            listOf(AurixIcons.Search, AurixIcons.Speed),
            showMe = Routes.SETTINGS,
            topic = TourTopic.LOOKS,
        ),
        TourStep(
            // #404, with #392 and the car's Long lines. Opens Lyrics & Sing at the group with "Lyrics earlier / later".
            V1_8_4, AurixIcons.Lyrics, tr(R.string.tour_184_lyrics_title),
            tr(R.string.tour_184_lyrics_body),
            listOf(tr(R.string.tour_184_lyrics_point_1), tr(R.string.tour_184_lyrics_point_2), tr(R.string.tour_184_lyrics_point_3)),
            listOf(AurixIcons.Timer, AurixIcons.Car),
            showMe = Routes.settings(SettingsPageId.LYRICS_SING.key, find = tr(R.string.ls_sources_and_timing)),
            topic = TourTopic.LYRICS,
        ),
        TourStep(
            // D53. Opens Player at Modes, where the lock screen and its options are.
            V1_8_4, AurixIcons.Lock, tr(R.string.tour_184_lock_title),
            tr(R.string.tour_184_lock_body),
            listOf(
                tr(R.string.tour_184_lock_point_1, tr(R.string.settings_player_same_look), tr(R.string.settings_player_lock_options)),
                tr(R.string.tour_184_lock_point_2),
                tr(R.string.tour_184_lock_point_3),
            ),
            listOf(AurixIcons.PlayCircle, AurixIcons.HeartFilled),
            showMe = Routes.settings(SettingsPageId.PLAYER.key, find = tr(R.string.settings_player_modes)),
            topic = TourTopic.PLAYING,
        ),
        TourStep(
            // D54, D55, D56 and #406. Opens Home & Library at Lists, with "Button to find the playing song".
            V1_8_4, AurixIcons.QueueMusic, tr(R.string.tour_184_lists_title),
            tr(R.string.tour_184_lists_body),
            listOf(
                tr(R.string.tour_184_lists_point_1, tr(R.string.go_to_the_playing_song)),
                tr(R.string.tour_184_lists_point_2, tr(R.string.hl_locate_button)),
                tr(R.string.tour_184_lists_point_3),
                tr(R.string.tour_184_lists_point_4),
                tr(R.string.tour_184_lists_point_5),
            ),
            listOf(AurixIcons.Album, AurixIcons.Library),
            showMe = Routes.settings(SettingsPageId.HOME_LIBRARY.key, find = tr(R.string.hl_lists)),
            topic = TourTopic.LIBRARY,
        ),
        TourStep(
            // D57 + #416, D58/D59, #413, and the fixes #432 and #429.
            V1_8_4, AurixIcons.QueueMusic, tr(R.string.also_new),
            tr(R.string.from_your_requests),
            listOf(
                tr(R.string.tour_184_also_shuffle),
                tr(R.string.tour_184_also_color),
                tr(R.string.tour_184_also_crossfade),
                tr(R.string.tour_184_also_glass),
            ),
            listOf(AurixIcons.Shuffle, AurixIcons.Stats),
            topic = TourTopic.PLAYING,
        ),
        TourStep(
            // #469, #477, face-down pause, #374, #481 and Open with Prism.
            V1_8_5, AurixIcons.QueueMusic, tr(R.string.also_new),
            tr(R.string.from_your_requests),
            listOf(
                tr(R.string.tour_185_also_history),
                tr(R.string.tour_185_also_search),
                tr(R.string.tour_185_also_face_down, tr(R.string.playback_face_down_pause)),
                tr(R.string.tour_185_also_dj),
                tr(R.string.tour_185_also_open_with),
            ),
            listOf(AurixIcons.Search, AurixIcons.Shuffle),
            topic = TourTopic.PLAYING,
        ),
        TourStep(
            // 1.8.6 Canvas. Opens the Player page at Cover, the group the Canvas row is in.
            V1_8_6, AurixIcons.AnimatedCover, tr(R.string.tour_186_canvas_title),
            tr(R.string.tour_186_canvas_about),
            listOf(
                tr(R.string.tour_186_canvas_point_1),
                // Owner, 2026-11-13: Canvas (the loops from music videos) and Animated covers are two settings.
                tr(R.string.tour_186_canvas_two, tr(R.string.canvas), tr(R.string.animated_covers)),
                tr(R.string.tour_186_canvas_point_3, tr(R.string.canvas_pick_video), tr(R.string.canvas_pick_part)),
                tr(R.string.tour_186_canvas_point_4),
            ),
            listOf(AurixIcons.Video, AurixIcons.Fullscreen),
            showMe = Routes.settings(SettingsPageId.PLAYER.key, find = tr(R.string.cover)),
            topic = TourTopic.LOOKS,
        ),
        TourStep(
            // 1.8.7 It just plays. Opens Backup & about at Diagnostics, where "Is playback working?" is.
            V1_8_7, AurixIcons.Play, tr(R.string.tour_187_plays_title),
            tr(R.string.tour_187_plays_about),
            listOf(
                tr(R.string.tour_187_plays_point_1),
                tr(R.string.tour_187_plays_point_2),
                tr(R.string.tour_187_plays_point_3),
                tr(R.string.tour_187_plays_point_4, tr(R.string.selftest_title), tr(R.string.diagnostics)),
            ),
            listOf(AurixIcons.Check, AurixIcons.Info),
            showMe = Routes.settings(SettingsPageId.BACKUP_ABOUT.key, find = tr(R.string.diagnostics)),
            topic = TourTopic.PLAYING,
        ),
        TourStep(
            // Opens the Player page at Cover: "Keep lyrics showing" is in the Canvas row's sheet there.
            V1_8_7, AurixIcons.Lyrics, tr(R.string.also_new),
            tr(R.string.tour_187_also_about),
            listOf(
                tr(R.string.tour_187_also_lyrics_line, tr(R.string.canvas_lyrics)),
                tr(R.string.tour_187_also_lyrics_right),
                tr(R.string.tour_187_also_blend, tr(R.string.crossfade)),
                tr(R.string.tour_187_also_lighter),
            ),
            listOf(AurixIcons.Shuffle, AurixIcons.Speed),
            showMe = Routes.settings(SettingsPageId.PLAYER.key, find = tr(R.string.cover)),
            topic = TourTopic.LYRICS,
        ),
        TourStep(
            V1_8_7_5, AurixIcons.Check, tr(R.string.also_new),
            tr(R.string.from_your_requests),
            listOf(
                tr(R.string.tour_1875_also_queue),
                tr(R.string.tour_1875_also_home),
                tr(R.string.tour_1875_also_busy),
                tr(R.string.tour_1875_also_heard),
            ),
            topic = TourTopic.PLAYING,
        ),
        TourStep(
            V1_8_7_6, AurixIcons.Check, tr(R.string.also_new),
            tr(R.string.from_your_requests),
            listOf(
                tr(R.string.tour_1876_also_loop),
                tr(R.string.tour_1876_also_eq),
                tr(R.string.tour_1876_also_kids),
                tr(R.string.tour_1876_also_cast),
                tr(R.string.tour_1876_also_history),
            ),
            // The release's last card carries the one line about supporting Prism (plan-1.8.7.6 §4.1 S6).
            support = true,
            topic = TourTopic.PLAYING,
        ),
        // 1.8.8, the first release under the two-card rule (plan-tour.md §3 C, D8): the headline, whose Show me uses the
        // coach, then "Also new"; four points each at most.
        // 1.8.9: lyrics you sync yourself and share (headline, Show me on the player's Lyrics button), then the rest.
        TourStep(
            V1_8_9, AurixIcons.Lyrics, tr(R.string.tour_189_lyrics_title),
            tr(R.string.tour_189_lyrics_about),
            listOf(
                tr(R.string.tour_189_lyrics_point_1, tr(R.string.sync_these_lyrics)),
                tr(R.string.tour_189_lyrics_point_2),
                tr(R.string.tour_189_lyrics_point_3, tr(R.string.share_to_lrclib)),
                tr(R.string.tour_189_lyrics_point_4, tr(R.string.report_wrong_lyrics)),
            ),
            listOf(AurixIcons.Sync, AurixIcons.Upload),
            showMe = Routes.HOME,
            topic = TourTopic.PLAYING,
            coach = ShowMeCoach(TourAnchor.PLAYER_LYRICS, tr(R.string.tour_189_lyrics_coach, tr(R.string.sync_these_lyrics)), openPlayer = true),
        ),
        TourStep(
            V1_8_9, AurixIcons.Check, tr(R.string.also_new),
            tr(R.string.tour_189_also_about),
            listOf(
                tr(R.string.tour_189_also_drag),
                tr(R.string.tour_189_also_shuffle, tr(R.string.played_tap_title)),
                tr(R.string.tour_189_also_episodes),
                tr(R.string.tour_189_also_widget),
            ),
            listOf(AurixIcons.Queue, AurixIcons.Library),
            support = true,
            topic = TourTopic.PLAYING,
        ),
        // 1.8.8.5: the queue (headline, Show me on Add to queue), then the Library's smaller things.
        TourStep(
            V1_8_8_5, AurixIcons.Queue, tr(R.string.tour_1885_queue_title),
            tr(R.string.tour_1885_queue_about),
            listOf(
                tr(R.string.tour_1885_queue_point_1, tr(R.string.add_to_queue_puts)),
                tr(R.string.tour_1885_queue_point_2, tr(R.string.tap_song_title)),
                tr(R.string.tour_1885_queue_point_3),
                tr(R.string.tour_1885_queue_point_4),
            ),
            listOf(AurixIcons.Shuffle, AurixIcons.Search),
            showMe = Routes.settings(SettingsPageId.PLAYBACK.key, find = tr(R.string.playback_queue_and_shuffle)),
            topic = TourTopic.PLAYING,
            coach = ShowMeCoach(TourAnchor.ADD_TO_QUEUE, tr(R.string.tour_1885_queue_coach)),
        ),
        TourStep(
            V1_8_8_5, AurixIcons.Check, tr(R.string.also_new),
            tr(R.string.tour_1885_also_about),
            listOf(
                tr(R.string.tour_1885_also_many),
                tr(R.string.tour_1885_also_hide, tr(R.string.hide_from_library)),
                tr(R.string.tour_1885_also_folders, tr(R.string.pin_to_the_top)),
                tr(R.string.tour_1885_also_likes),
            ),
            listOf(AurixIcons.Library, AurixIcons.Folder),
            support = true,
            topic = TourTopic.LIBRARY,
        ),
        TourStep(
            // Mix as it ships (Automix, Blend when I skip, your own transitions). Opens Playback at Song to song, the
            // hole on the Crossfade row.
            V1_8_8, AurixIcons.Equalizer, tr(R.string.tour_188_mix_title),
            tr(R.string.tour_188_mix_about),
            listOf(
                tr(R.string.tour_188_mix_point_1, tr(R.string.crossfade)),
                tr(R.string.tour_188_mix_point_2),
                tr(R.string.tour_188_mix_point_3),
                tr(R.string.tour_188_mix_point_4),
            ),
            listOf(AurixIcons.Shuffle, AurixIcons.Queue),
            showMe = Routes.settings(SettingsPageId.PLAYBACK.key, find = tr(R.string.playback_song_to_song)),
            topic = TourTopic.PLAYING,
            coach = ShowMeCoach(TourAnchor.CROSSFADE, tr(R.string.tour_188_mix_coach)),
        ),
        TourStep(
            V1_8_8, AurixIcons.Check, tr(R.string.also_new),
            tr(R.string.tour_188_also_about),
            listOf(
                tr(R.string.tour_188_also_guide),
                tr(R.string.tour_188_also_sing, tr(R.string.ls_sing_button)),
                tr(R.string.tour_188_also_radio, tr(R.string.radio_started)),
                tr(R.string.tour_188_also_tv, tr(R.string.clear_cache)),
            ),
            listOf(AurixIcons.Mic, AurixIcons.Tv),
            support = true,
            topic = TourTopic.PLAYING,
        ),
        TourStep(
            V1_7, AurixIcons.Update, tr(R.string.stay_in_the_loop),
            tr(R.string.let_aurix_tell_you_when_something),
            listOf(
                tr(R.string.download_progress),
                tr(R.string.new_releases_from_artists_you_star),
            ),
            kind = TourStep.Kind.NOTIFICATIONS,
            topic = TourTopic.FINDING,
        ),
    )

    /** The steps of the releases up to this build: What's new and the Guide draw from these. */
    val steps: List<TourStep> = allSteps.filter { it.since <= BuildConfig.VERSION_CODE }

    private fun prefs(context: Context) = context.getSharedPreferences("tour", Context.MODE_PRIVATE)

    /** The versionCode of the last tour finished or skipped; 0 for none (a new install, or one from before tours). */
    fun seenVersion(context: Context): Int = prefs(context).getInt("seen_version", 0)

    /** The tour is done for this version: later only newer steps are shown. */
    fun markSeen(context: Context) = prefs(context).edit().putInt("seen_version", BuildConfig.VERSION_CODE).apply()

    /** The steps someone who last saw the tour at [seen] hasn't seen: all of them for 0. */
    fun stepsAfter(seen: Int): List<TourStep> = steps.filter { it.since > seen }
}
