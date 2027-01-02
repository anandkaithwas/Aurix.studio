# Aurix.Studio

**Your Personal AI DJ & Music Studio.** Android music player for phones and TV, based on the open-source app Prism
(GPL-3.0) — Prism is the playback foundation, not the product identity. Kotlin, Jetpack Compose, Media3, Room,
DataStore. Package `com.aurix.studio`. Android 8+ (minSdk 26).

Product pillars: **LISTEN** (premium playback), **MIX** (AI DJ, beat sync, DJ Workspace, DJ personalities),
**CREATE** (Mashup Studio, Open Mic). Start with `docs/AURIX_PRODUCT_VISION.md`,
`docs/AURIX_TECHNICAL_ROADMAP.md`, `docs/AURIX_IMPLEMENTATION_STATUS.md` and `docs/AURIX_PRODUCT_DECISIONS.md`
before changing product behaviour. The implementation report and reference audit are under `docs/` too.

## Check the branch first

- `main` has everything (2 January 2027: `fix/music-video-mode`, `fix/ai-dj-hands` and `fix/mix-studio` are in it). Start new
  work from it on a new `fix/…` branch. There is one AI DJ screen, `ui/screens/DjScreen.kt`. `fix/reference-features` and
  `aurix-rebrand-complete` are older ancestors.
- 1.10.0 isn't published: the owner wants APKs for his own testing ("Build & Release Aurix.Studio APK" with Publish not ticked:
  the signed app under its own name, as an artifact). Never publish unless he asks for it.
- `dev/build-env-setup` (Phase 3: lint fixes + its own CI workflow) is **not** joined into this line yet; don't cherry-pick
  from it without checking what it touches.
- Nothing comes from Prism any more: the daily merge was taken out at the owner's wish (1 January 2027). Don't merge, fetch or
  cherry-pick from it, and don't bring the workflow back.

Say which branch you are on before changing anything. Don't merge one into another unless asked.

## Build and check

JDK 21 (17 also builds) and Android SDK 37. On Windows use `.\gradlew.bat`.

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:testDebugUnitTest --tests '*TranslationsTest*'
./gradlew :app:lintDebug
./gradlew :app:assembleDebug -PsideBySide    # installs beside the normal app
```

The whole test run is large: run the classes near your change first. Some tests call live music services and can fail
for that reason, and a few depend on timing. Run a failed one again alone before blaming or excusing the change:
`scripts/rerun-failed-tests.sh` does that, and so does the "Build check" workflow (on `fix/**`).

## Where things are

| Area | Place in `app/src/main/java/com/aurix/studio/` |
|---|---|
| Wiring of all classes, by hand (no Hilt or Dagger) | `AppContainer.kt` |
| Playback, AI DJ, Open Mic, Android Auto | `playback/` |
| AI Equalizer: listening and tuning; its panel | `playback/AiEq.kt`; `ui/screens/AiEqPanel.kt` |
| YouTube Music requests and parsing | `data/innertube/`, `data/stream/` |
| Lyrics | `data/lyrics/` |
| Suggestions and their language rule | `data/foryou/`, `data/lang/` |
| Mashups (2 to 10 songs) | `playback/mashup/`; `ui/screens/MashupScreen.kt` |
| Database | `data/db/`, schemas in `app/schemas/` |
| Music or video | `ui/ModeChooser.kt`; video home in `ui/screens/PhoneVideosScreen.kt` (`VideoHome`), its YouTube side in `OnlineVideosScreen.kt` |
| The phone's videos | `data/local/PhoneVideos.kt`, `VideoPlaces.kt`; player in `ui/video/` |
| Screens, theme, TV | `ui/`, `ui/theme/`, `ui/tv/` |

## Product rules from the owner

- No Spotify or Discord: no code, text, icon, widget or link. The one exception is `data/RetiredAccounts.kt`, which cleans up
  after old versions.
- Suggest only Hindi, Bhojpuri, Punjabi and Haryanvi music. Other languages appear only when searched for. Search, the
  library, playlists and history are never filtered.
- Visible text says Aurix.Studio, never Prism. Internal classes, components and string keys are Aurix's (`AurixTheme`,
  `AurixIcons`, `aurix_*`); `PrismDatabase` and other persisted names stay (see `docs/AURIX_PRODUCT_DECISIONS.md`).
- Replay is gone on purpose (Rewind, recaps, milestones, its widgets and notices). Play history stays: the mixes and the AI DJ
  use it. The AI DJ has Replay's tab. There is no artist picker.
- No holiday or season message ever comes up by itself. The season's Vibes stay, for who picks them.
- DJ mode has no button in the player, its menu or the queue: the AI DJ's own page is where it starts and is steered.
  One tap on its Start key must always lead to music, also on a new install (`firstSet` in `DjScreen.kt`).
- Home never offers to download songs ahead (Offline Boost's switch is in Downloads & data), and the app's own account is
  never offered: there is no server. Who made one before still sees it.
- Each time the app is opened (`ui/AppOpens.kt`), Home is made anew, the artists' releases are looked for (once an hour at
  most) and the AI DJ's console is another one: layout and lamps are never the last one's (`DjConsoleLook.next`).
- Remixes, mashups and DJ mixes are wanted (`data/lang/Remixes.kt`): Home has shelves of them, radios keep them though they're
  videos without a song version, one of unknown language may be suggested, and Autoplay and the AI DJ's moods put some
  between the songs (up to 10 minutes long; nonstop mixes are only on Home, for who picks one).
- Home has a shelf of every kind YouTube has (new releases, albums, playlists, artists, videos, live), each in the four
  languages in turn (`SuggestLanguages.kindShelves`). It's morning from midnight on (`greetingFor`).
- Covers are four fifths of the sizes the screens were drawn with (`COVER_SCALE`). The DJ console is the
  other way: from one side of the screen to the other and low, its mixer between the decks (`DjScreenTest.everyConsoleIsWideAndLow`).
- Home is music first (`ui/screens/HomeFront.kt`, the owner's mockup of 27 December 2026): the last record, the languages, four
  songs, the mixes as large cards, then the studio's four quiet keys. No banner about the app, and no colored tiles.
  A language picked there keeps Home to it until the app is opened again; what can't be told by language waits.
- There is no Video DJ: it was removed at the owner's wish.
- Songs play as songs: a music video in any queue plays as its song until the listener presses Video (`songsEverywhere`).
- "Music or video?" is two stages of colored light meeting at a slash, a record and a running film, not boxes (the owner found the
  dark decks dull); the one picked sweeps over the other. Its colors come from the accent.
- The app opens with "Music or video?" (`ui/ModeChooser.kt`; `behavior.openIn` remembers an answer, asked again in Tabs & mini
  player). Not while something plays or before it's set up. Nothing on it moves for longer than a few seconds: a page that
  draws without an end takes its time from the music ("Videos and AI DJ on a device" compares the set with main's). The video side's home is `Routes.VIDEO_HOME`, without the music
  tabs. No VLC anywhere: the plan for our own player is `docs/AURIX_VIDEO_ENGINE.md`.
- The phone's videos have a player of their own (`ui/video/VideoPlayerActivity.kt`), never the music's: nothing of the DJ or the
  equalizer touches a film. What can't be decoded is said, never hidden. Their files are never changed.
- The video side's YouTube (`ui/screens/OnlineVideosScreen.kt`, `data/video/`) is all of YouTube, not only music: it opens on kinds in the
  four languages, search shows everything, and it plays in the same player. The music side's page (`YouTubeScreen.kt`) stays music.
- "Because you played" and "Playlists for you" (`data/foryou/Because.kt`) are on Home from what was really listened to, in the four
  languages only. Deezer and Last.fm are told a singer's name and nothing else. The video side's "Because you watched" goes by `VideoPlaces.watched`.
- The tour (`ui/tour/`) is six steps done for real (play, player, lyrics, AI DJ, Vibes, video), What's new with at most two cards a
  release, and the Handbook. It wears the first screen's stages (`TwoStages`, `StageLight`). A release with something new gets its cards,
  and a card about something taken out goes.
- Every format plays in that one player: the phone's decoder first, then our engine's (`ui/video/engine/`, FFmpeg in
  `libaurixvideo.so`). Its library is built by `tools/video-engine/build.sh` and committed; never swap in a ready-made player.
- Menus (`ui/components/ActionSheet.kt`) are studio panels, dark on every page, their actions pads two by two: never the
  cover's frost behind words again (a white cover washed them out).
- The app opens in other colors each time (`ui/theme/ThemeShuffle.kt`), never touching light or dark or the stored colors.
- The AI DJ's hand-overs are its own (`playback/DjMoves.kt`): on bar lines, out of one excerpt into the next.
- Beats are kept together by each song's own beats, never by one tempo for the whole song: `playback/BeatTracker.kt` hears
  them, `BeatClock.kt` says where they are, `BeatSynchronizer.kt` steers (bounded; it lets go where the beat isn't clear).
  Mashups stretch beat by beat by the same (`playback/mashup/BarGrid.kt`).
- The AI DJ and Mashup read keys and tempos over Wi-Fi and mobile data, or Wi-Fi only: one choice, on the AI DJ's page
  (`dj_on_cellular`, `AppContainer.djMayRead`). Ordinary playback's measuring keeps its own switch.
- The AI DJ prepares the next two songs ahead (`playback/stem/DjDecks.kt`): both are split into vocals, melody, music and
  rhythm (`LayerSplitter.kt`) and mixed live by the mood's own recipe with synthesized effects (`DjRecipe.kt`, `DjSounds.kt`,
  `DeckMixer.kt`). `LiveDeckProcessor` plays that in the hand-over's second player; the main player is brought in step behind
  it. Where the decks aren't ready in time, the ordinary blend plays: a set never waits. The console's layer lamps show
  what's really heard.
- What the AI DJ knows of DJing is its skill book (`playback/DjSkills.kt`): each `DjSkill` is a lesson in words and the same as
  a rule. Every decision asks it afresh (`DjSkillBook.ask`): the set's order, how much of a song is played, the hand-over and
  the decks' layers. Teach it by adding a skill there, with a test; one that knows too little about a song says nothing.
- On the decks nothing of one song that has a pitch is heard over another key's (`DjRecipe.clashing`), voices are cut where the
  singer breathes (`DjRecipe.sung`), levels cross at equal power, and peaks are turned down, never clipped (`DeckMixer`).
- A crossfade is made for its two songs (`playback/PairBlend.kt`): the listener's curve, evened out for a song's own fade-out or
  quiet intro, and one bass at a time where both have one. The player's bar draws the same (`BlendMark.pair`, `BlendIn.pair`).
- Lines of music (sixteen beats) are heard from where the song's energy turns (`playback/PhraseMap.kt`); nothing is moved for
  them where they aren't clear. The AI DJ keeps its songs at one level whatever Normalize says.
- The desk under the console (`ui/screens/DjDesk.kt`) is the AI DJ by hand: what's picked there (`playback/DjHands.kt`) is for
  the song playing only and comes before the skills; the decks made ready aren't played then, as they were made for the AI DJ's way.
- The AI DJ's page is made of panels (`DjPanel`, `data/DjSetup.kt`): a new one goes into `DjLayout`, `DjScreen.kt` and the setup page (`DjSetupScreen.kt`). What a
  quick control, a gesture, a keyboard's key or the widget does is a `DjAction` (`playback/DjAction.kt`): add it there, once.
- Sets are kept by `data/DjLog.kt` (files on the phone, the last 60) and scored by `DjScores`, from what was measured only; what wasn't measured is left out, never guessed,
  and the page says that it can't judge the sound.
- Stem Studio (`playback/mashup/StemMaker.kt`, `ui/screens/StemScreen.kt`) uses Open Mic's voice separation; its files are never in a backup.
- Mix recording (`record/`) is Android's playback capture of this app alone: asked for each time, kept on the phone, never in a backup.
- A mood is more than a name: its recipe, its speed (`DjPersonality.pace`) and songs of its own (`SuggestLanguages.moodSet`).
- The app's own Vibes (28 December 2026) are the studio and the places its music comes from: Night Session, Tape Room, Ganga
  Ghat, Sarson, Baraat, Sawan, Mehfil, Akhada and Lights Out (`BuiltInLooks`). Each has its own page, light or dark, accent
  and type, and a background drawn for it (`ui/theme/VibeDesigns.kt`). Don't bring Prism's back (Paper, Midnight, Neon, Soft,
  Studio, Minimal, Vinyl, Classic); their ids only lead to the nearest one.
- The Vibe Crate (`themes/`, `LookGallery`; Prism's community gallery until 28 December 2026) has more of our own (Truck Art,
  Phulkari, Jugnu, Kohra, Chai Tapri, Dhaba: `tools/vibe_crate.py` writes them) and listeners' Vibes by pull request. The list is
  packed into the app; only Refresh asks GitHub. Never credit a Vibe to someone who didn't make it.
- Style Studio opens on the rack: the Vibe worn now and every other's sleeve, worn by a tap. The desks are under it.
- A mashup is made of two to ten songs. Mashup asks for the first song, then the second with suggestions (`playback/mashup/MashupPicks.kt`, ranked by
  `MashupMatch.kt`). It never picks a song by itself, and search and the listener's own songs are always there.
- Beat Loop (`playback/LoopCore.kt`, `LoopProcessor.kt`, `BeatLoop.kt`) gives a stretch of the song again inside the effects
  chain, never by seeking. The player's own place waits at the loop's end meanwhile, so read `PlayerConnection.position` for
  where the song is heard. A change the player makes only once its sound has run out (speed, pitch) goes through `keepingLoop`.
- The Queue Rack (`playback/QueueRack.kt`) keeps the last 10 queues moved on from, as `SavedQueue` has them. A song tapped by
  itself, with what Autoplay added, isn't one.
- How the app looks is in Style Studio (`ui/screens/settings/StyleStudio.kt`), one entry on the Settings root.
- Features have their own names, the same in all languages (table below). Never show Prism's names for them.
- Keep the credit to Prism and the GPL text on the licences page and in the README: the licence requires it.

### Feature names

The code keeps the old names (`sing/`, `LookStore`, `Canvas`); only the text on screen changed.

| In the code | On screen | In the code | On screen |
|---|---|---|---|
| Sing | Open Mic | Immersive mode | Theatre mode |
| DJ mode | AI DJ | Performance mode | Lite mode |
| Smart Shuffle | Flow Shuffle | Smart Downloads | Offline Boost |
| Made for you | Aurix Mixes | Daily Mix | Daily Wave |
| Release Radar | Fresh Drops | Quick picks | Jump In |
| Speed dial | Quick Grid | On repeat | Heavy Rotation |
| Repeat rewind | Throwbacks | Forgotten favorites | Rediscover |
| New to you | First Listen | Deep cuts | Hidden Gems |
| On this day | Time Machine | Best part | Peak Moment |
| Look | Vibe | Canvas | Live Loops |
| Community gallery | Vibe Crate | | |
| Blend | Duo Mix | Listen together | Sync Party |
| Connect | Aurix Link | Spatial | Aurix Surround |
| Handoff | Device Switch | Bring your history | History Import |
| Saved while playing | Play Cache | Guide | Handbook |
| First steps | Quick Start | Split light | Aurix Colors |
| Your light | Halo | Spectrum / White light | Vivid / Pearl |
| Make it yours | Style Studio | Theme & colors | Color Desk |
| Text & icons | Type Desk | Player (settings) | Player Desk |
| Lyrics & Sing | Lyrics Desk | Home & Library | Home Desk |
| Tabs & mini player | Bar Desk | Customize Home | Home Mixer |
| Customize this / by tapping | Touch Up | Equalizer | AI Equalizer |
| A-B repeat, looper | Beat Loop | Saved queues | Queue Rack |

## The look (redesigned 20 December 2026)

One idea: a studio. Keep it when adding screens, and don't bring back Prism's rainbow, frosted grey pages, thin titles,
floating glass pills or pastel tiles.

- Colours: cool grey or blue-black pages with lifted panels; one lit color from the accent (`colorScheme.signal` /
  `onSignal`). Hardware (the DJ console, Home's "last played" deck) uses `Studio` in `ui/theme/Studio.kt` and is dark on
  light pages too.
- Type: Manrope, with heavy Urbanist titles (`AppFonts.titles`). Corners: `LocalUi.current` `card`, `tile`, `key`.
- The console is `ui/screens/DjConsole.kt`. Its meters, tempos, keys and fader show real readings or nothing: never
  animate made-up ones. Moving values are read inside draw blocks.

- The AI Equalizer's panel shows what its filters really do (`AiEqState.curve`), and says it's listening while it is.
- Text on a studio panel or the first screen names its own ink (`Studio.INK`, `Studio.inkOn`): page buttons follow the
  theme, and white words on one of them can't be read in the light theme.

## Data use and size

- Pictures are fetched at the size they're shown (`FitArtInterceptor`), never bigger; ask for a cover with `hiRes` as before.
- On mobile data Home's kind shelves wait until the listener starts down the page, and the AI DJ looks at 16 songs ahead
  instead of 40. A song the decks need is saved whole once (`DjDecks.bring`) and measured from that, never fetched again to
  be measured.
- Bundled fonts go through `tools/slim_fonts.py` first (same characters, same look); one with a reserved name stays as it is.
- The compact build is `:app:assembleRelease -Pr8` (`app/r8-trial.pro`): "Compact APK" on GitHub builds it and uses it on an
  emulator (`scripts/smoke-test.py`). The normal release doesn't use it (below).

## Rules that must not break

- A database change needs a version bump, a migration and its schema file. Never drop user data.
- Text goes in `values/strings.xml` and every `values-*/strings.xml`, with the same placeholders.
- Don't turn on code shrinking for the normal release: NewPipe Extractor and Rhino need reflection.
- A new library needs a GPL-compatible licence and an entry in `ui/screens/LicensesPage.kt`.
- No tracking or analytics. Never send the YouTube session to another service.
- Never change the application ID or the signing key: installed apps could no longer update.
- A release: raise `versionCode` and `versionName`, name the changelog's section `## Aurix.Studio <version>`, then the owner runs "Build &
  Release Aurix.Studio APK" on GitHub with Publish ticked. It checks the signature and never replaces a version that's out.

## Finishing a change

1. Keep existing behaviour and other people's edits. Change only what the task needs.
2. Add or update a test for logic.
3. Run the checks and report the real result. If they could not run, say so; never claim a build passed.
4. Work on a branch. Commit, push, merge or release only when asked.
