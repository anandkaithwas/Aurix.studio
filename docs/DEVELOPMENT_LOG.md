# AURIX Studio — Development Log

Chronological record for handoff continuity. Facts marked **verified** were checked against Git/source in this session; build/test execution status is explicitly stated.

## 2026-12-09 — AI DJ dedicated screen source commit (upstream/feature work, verified in Git)
- **Commit:** `346e8c9aaff1fd7d349c21daecb4dd7670ae13f8` (author: anandkaithwas, 2026-12-09 17:04:31 +0530)
- **Message:** "Add dedicated AI DJ control screen and Home entry point"
- **Files affected:** `app/src/main/java/com/aurix/studio/MainActivity.kt`, `app/src/main/java/com/aurix/studio/ui/Nav.kt`, `app/src/main/java/com/aurix/studio/ui/screens/AiDjScreen.kt`, `app/src/main/java/com/aurix/studio/ui/screens/HomeScreen.kt`
- **Verification performed:** commit exists in repo history/remotes; diff inspected.
- **Known limitations:** screen was not on `main` at that point; later localization/cherry-pick needed.
- **Next action:** integrate safely into main.

## 2026-12-19 — Upstream sync/release workflow baseline on main (verified)
- **Commit:** `477d6c1d` — "Add automated upstream sync and release workflows for Aurix.Studio"
- **Files/modules affected:** `.github/workflows/*` (Aurix sync/release automation; verified by commit message/history context).
- **Verification performed:** commit present on `main`/`origin/main`.
- **Known limitations:** prior assessment identified hardening gaps (direct-to-main sync risk, floating actions, debug-sign fallback, missing checksum verification). Hardening work was done on `development/aura-code-hardening` (local branch) but not merged to main in this session.
- **Next action:** review/merge hardening via PR after CI validation.

## 2026-12-19 — AI DJ screen cherry-picked to main (verified)
- **Commit:** `0bd24a90cb506c8797eaf43e38eb71ff4ced5561` (cherry-pick of `346e8c9a`)
- **Message:** "Add dedicated AI DJ control screen and Home entry point"
- **Files affected:** `MainActivity.kt`, `ui/Nav.kt`, `ui/screens/AiDjScreen.kt` (new), `ui/screens/HomeScreen.kt`
- **Verification performed:** Git cherry-pick completed; diff inspected; pushed to `origin/main`.
- **Known limitations:** contained hardcoded English UI strings (fixed by next commit).
- **Next action:** localize strings.

## 2026-12-19 — AI DJ strings localized (verified)
- **Commit:** `e0a3050e60bf599ecc8c49dd36f92dcdd17a67a5`
- **Message:** "feat: localize AI DJ screen strings"
- **Files affected:** `AiDjScreen.kt`, `HomeScreen.kt`, `app/src/main/res/values/strings.xml`, and 31 locale `values-*/strings.xml` files (added `dj_screen_*` keys).
- **Verification performed:** diff inspected; resource keys present in base + locale files; screen now uses `tr(R.string.dj_screen_*)`.
- **Known limitations:** locale values are English fallback text (not translated); unused `trp` import may trigger lint.
- **Next action:** run lint/tests/build and perform device QA.

## 2026-12-19 — AI DJ integration verification pass (static only)
- **Commit/context:** verified on `main` = `origin/main` = `e0a3050e` (clean working tree at verification time).
- **Changes introduced:** none (inspection only).
- **Verification performed (executed):**
  - Git state/log/diff verification.
  - Source inspection of AI DJ screen/navigation/playback wiring (`AiDjScreen.kt`, `Nav.kt`, `MainActivity.kt`, `HomeScreen.kt`, `PlayerConnection.kt`, `PlaybackService.kt`, `DjMode.kt`).
- **Verification attempted but blocked (executed, failed due missing toolchain):**
  - `./gradlew --version` — failed: `JAVA_HOME is not set and no 'java' command could be found in your PATH.`
  - `./gradlew :app:assembleDebug` — not run to completion (same blocker).
  - `./gradlew :app:testDebugUnitTest` — not run to completion (same blocker).
  - `./gradlew :app:lintDebug` — not run to completion (same blocker).
- **Known limitations:** no runtime/device confirmation; no Gradle build/test/lint results.
- **Next action:** install/configure JDK + Android SDK, run required Gradle tasks, fix real issues.

## 2026-12-19 — Persistent project memory checkpoint (verified)
- **Commit:** `4c6c3872` (branch `docs/project-progress-checkpoint`, pushed to `origin/docs/project-progress-checkpoint`)
- **Changes introduced:** documentation/checkpoint files + reusable progress-save script only.
- **Files affected:** `docs/PROJECT_STATUS.md`, `docs/DEVELOPMENT_LOG.md`, `docs/NEXT_STEPS.md`, `docs/AGENT_HANDOFF.md`, `scripts/save-progress.sh`.
- **Verification performed:** file presence, `bash -n scripts/save-progress.sh` passed, scoped staging rules, no app source changes.
- **Known limitations:** checkpoint is not on `main` until PR is merged.
- **Next action:** open/merge docs PR, then continue with toolchain + build/test/lint.

## 2026-12-19 — Phase 2 toolchain setup probe (dev/build-env-setup)
- **Branch:** `dev/build-env-setup` (from `main` `e0a3050e`)
- **Changes introduced:** no app source changes; environment diagnosis + JDK install verification + docs updates.
- **Environment (verified):**
  - Termux-like Android environment (`pkg` present, `PREFIX=/data/user/0/ai.antidev/files/usr`, aarch64).
  - Storage: `/data` ~223G total / 208G used / 15G avail (94%) after JDK install.
  - Before install: `java`/`javac` missing, `JAVA_HOME`/`ANDROID_HOME`/`ANDROID_SDK_ROOT` unset, no `sdkmanager`/`adb`, no Android SDK dirs.
- **JDK install (verified, existing background session):** inspected running `pkg install -y openjdk-21` (PID 14756/apt PID 14797) — completed successfully. `openjdk-21 21.0.13.1` installed.
- **Post-install verification (executed):**
  - `java -version` => OpenJDK 21.0.13.1 (PASS)
  - `javac -version` => javac 21.0.13.1 (PASS)
  - `JAVA_HOME` configured for shell: `$PREFIX/lib/jvm/java-21-openjdk` (PASS; not global)
  - `./gradlew --version` (with JAVA_HOME set) => Gradle 9.8.0, Kotlin 2.4.10, Groovy 4.0.33, Launcher JVM 21.0.13.1 (PASS, exit 0)
- **Build/test/lint (executed, blocked by missing Android SDK):**
  - `./gradlew :app:assembleDebug` => FAILED (exit non-zero) — `SDK location not found. Define a valid SDK location with an ANDROID_HOME environment variable or by setting the sdk.dir path.../local.properties`
  - `./gradlew :app:testDebugUnitTest` => FAILED (exit 1) — same SDK location error
  - `./gradlew :app:lintDebug` => FAILED (exit 1) — same SDK location error
- **Android SDK assessment:** No local SDK/cmdline-tools. Project requires `compileSdk 37` (AGP 9.4.1). Installing full command-line SDK + platform 37 + build-tools on-device is not recommended with only ~15G free and no existing SDK; emulator images must not be installed. Preferred reproducible path: GitHub Actions Ubuntu runner (setup-java + Android SDK components) or external pre-provisioned SDK + `local.properties`.
- **Known limitations:** No debug APK produced; no unit/lint results. No app code changes made.
- **Next action:** run assemble/test/lint in CI or on a machine with Android SDK; record real outputs; fix verified issues on a dev branch.

## 2026-12-19 — Phase 3.1: unit-test failure investigation and CI isolation (dev/build-env-setup)
- **Authoritative failed run:** https://github.com/anandkaithwas/Aurix.studio/actions/runs/50482374208 (`50482374208`, push at `4a74dc21`).
- **Reported step results:** `Build status` success (exit 0); `Unit test status` failure (exit 1; `3912 tests completed, 89 failed, 13 skipped`); `Lint status`, `Locate debug APK`, `Upload debug APK artifact` skipped because the workflow was sequential and had no always-run report upload. The earlier PR-event run `50482379749` also failed on a transient `org.jetbrains.kotlin.android:2.4.20` resolution error.
- **Evidence retrieved:** complete `gh run view ... --log` (24,198 lines) saved and parsed; no test XML artifacts existed for that run because the workflow did not upload reports. A failure-upload step was added before the re-run so XML/HTML reports are available even when tests fail.
- **Classification of all 89 failures (after full investigation):** A (stale Prism branding/UI text) 25; B (incorrect test source/resource paths or package-aware regexes) 51; C (Room schema/migration fixture path) 6; E (pixel/screenshot golden comparisons) 6; G (Robolectric lazy-list measurement race) 1. No genuine application logic regression (D) and no dependency/environment failure (F) was found in this run.
- **Exact reconciliation:** 25 (A) + 51 (B) + 6 (C) + 6 (E) + 1 (G) = **89** unique failing test methods, matching Gradle's `89 failed`. The earlier 83-count summary omitted the six `MigrationTest` schema-fixture failures (`v8CountsSongsUnderTheirMainArtist`, `v9AddsImportedHistoryApart`, `v10AddsSongTraits`, `v11AddsSongTags`, `v12AddsCanvasClips`, `v13AddsTransitions`), classified C. No test method appears twice; the 90th `FAILED` line in the raw log is the Gradle task itself, not a test.
- **Key distinction:** historical `com.prism.music.data.db.PrismDatabase` schema JSON files are intentional migration fixtures and were preserved. Only the test that points at them was corrected. Class names such as `PrismTheme`, `PrismIcons`, `PrismDatabase`, comments, and upstream compatibility text were left alone.

### Failure matrix (run 50482374208)
| Test class | Test method | Failure message (first line) | Class | Root cause |
|---|---|---|---|---|
| AccountsSharingPageTest | theOldRoutesAndSearch |     java.io.FileNotFoundException: src/main/java/com/prism/music/ui/screens/settings/AccountsSharingPage.kt (No such file or directory) | B | Test read pre-rebrand source path |
| AccountsSharingPageTest | aSessionShowsOnlyWhatItReads |     java.lang.AssertionError: Songs you like in Spotify are brought into Aurix.Studio and liked here once matched. Nothing is written to Spotify: a like in Aurix.Studio stays in Aurix.Stu... | A | Stale lowercase "brought into prism" assertion |
| AccountsSharingPageTest | theLinksLeadToTheirOwnScreens |     java.io.FileNotFoundException: src/main/java/com/prism/music/ui/screens/settings/AccountsSharingPage.kt (No such file or directory) | B | Test read pre-rebrand source path |
| BroughtMessageTest | playsAndLibraryAreBothSaid |     org.junit.ComparisonFailure: expected:<... plays of 40 songs. [Prism] is matching them no...> but was:<... plays of 40 songs. [Aurix.Studio] is matching them no...> | A | Stale Prism UI text expectation |
| CarPageTest | theBluetoothCarsScreen |     org.junit.ComparisonFailure: expected:<...the screen on while [Prism] plays through your ...> but was:<...the screen on while [Aurix.Studio] plays through your ...> | A | Stale Prism UI text expectation |
| CarPageTest | theLinkAndTheOldRoutes |     java.io.FileNotFoundException: src/main/java/com/prism/music/ui/screens/settings/CarPage.kt (No such file or directory) | B | Test read pre-rebrand source path |
| DownloadsDataPageTest | useMobileDataForIsChipsOverTheEightSwitches |     java.io.FileNotFoundException: src/main/java/com/prism/music/ui/screens/settings/DownloadsDataPage.kt (No such file or directory) | B | Test read pre-rebrand source path |
| EpisodeSearchTest | bothKindsOfShowPageHaveTheField |     java.io.FileNotFoundException: src/main/java/com/prism/music/ui/screens/PodcastsScreen.kt (No such file or directory) | B | Test read pre-rebrand source path |
| FirstRunOrderTest | theHolidayQuestionAsksFirst |     java.io.FileNotFoundException: src/main/java/com/prism/music/MainActivity.kt (No such file or directory) | B | Test read pre-rebrand source path |
| FirstRunOrderTest | homeAsksBeforeEitherOfferCard |     java.io.FileNotFoundException: src/main/java/com/prism/music/ui/screens/HomeScreen.kt (No such file or directory) | B | Test read pre-rebrand source path |
| HistoryNoPlaysTest | aHistoryWithNoMusicSaysHowManyEntriesItRead |     org.junit.ComparisonFailure: expected:<Nothing [Prism] can bring was in it...> but was:<Nothing [Aurix.Studio] can bring was in it...> | A | Stale Prism UI text expectation |
| HistoryNoPlaysTest | theLiveRowSaysWhereItStands |     org.junit.ComparisonFailure: expected:<...usic didn't answer. [Prism] tries again later> but was:<...usic didn't answer. [Aurix.Studio] tries again later> | A | Stale Prism UI text expectation |
| HistoryNoPlaysTest | playsThatWereAllPrismsOwnSaySo |     org.junit.ComparisonFailure: expected:<...hat play was one of [Prism]'s own, already coun...> but was:<...hat play was one of [Aurix.Studio]'s own, already coun...> | A | Stale Prism UI text expectation |
| I18nGuardTest | noTextIsWrittenInTheCode |     java.io.FileNotFoundException: src/main/java/com/prism/music/ui/components (No such file or directory) | B | Test read pre-rebrand source path |
| LockScreenPlayerLookTest | offInPerformanceModeIsQuietAsBefore |     java.lang.AssertionError: pixels that differ from 1.8.3.1's Quiet expected:<0> but was:<63> | E | Stale lock-screen golden image baseline |
| LockScreenPlayerLookTest | offCoverIsAsBefore |     java.lang.AssertionError: COVER with the look off: pixels that differ from 1.8.3.1's expected:<0> but was:<79> | E | Stale lock-screen golden image baseline |
| LockScreenPlayerLookTest | theLookFollowsThePlayersSettings |     java.lang.AssertionError: off: as 1.8.3.1 expected:<0> but was:<79> | E | Stale lock-screen golden image baseline |
| LockScreenPlayerLookTest | offQuietIsAsBefore |     java.lang.AssertionError: QUIET with the look off: pixels that differ from 1.8.3.1's expected:<0> but was:<63> | E | Stale lock-screen golden image baseline |
| LockScreenPlayerLookTest | offLyricsIsAsBefore |     java.lang.AssertionError: LYRICS with the look off: pixels that differ from 1.8.3.1's expected:<0> but was:<116> | E | Stale lock-screen golden image baseline |
| LockScreenPlayerLookTest | offFullIsAsBefore |     java.lang.AssertionError: FULL with the look off: pixels that differ from 1.8.3.1's expected:<0> but was:<75> | E | Stale lock-screen golden image baseline |
| LooksPageTest | oldLinksAndSearchLandOnTheGroups |     java.lang.AssertionError: Aurix.Studio's Looks › Aurix.Studio's Looks | A | Stale "Prism's Looks" breadcrumb expectation |
| LooksPageTest | withDefaultsItIsSixGroups |     java.lang.AssertionError: expected:<[Prism's Looks, Your Looks, Community, Get a Look, Day and night, History and editing]> but was:<[Aurix.Studio's Looks, Your Looks, Community, Get ... | A | Stale Prism UI text expectation |
| LooksPageTest | inDarkLightAndPerformanceModeItDrawsTheSame |     java.lang.AssertionError: expected:<[Prism's Looks, Your Looks, Community, Get a Look, Day and night, History and editing]> but was:<[Aurix.Studio's Looks, Your Looks, Community, Get ... | A | Stale Prism UI text expectation |
| LyricsSingButtonTest | theLyricsButtonsReadTheSetting |     java.io.FileNotFoundException: src/main/java/com/prism/music/ui/player/SingControls.kt (No such file or directory) | B | Test read pre-rebrand source path |
| LyricsTitleSwipeTest | theTitleRowOverTheLyricsHasTheSwipe |     java.io.FileNotFoundException: src/main/java/com/prism/music/ui/player/NowPlaying.kt (No such file or directory) | B | Test read pre-rebrand source path |
| MigrationTest | v13AddsTransitions |     java.io.FileNotFoundException: schemas/com.aurix.studio.data.db.PrismDatabase/12.json (No such file or directory) | C | Room schema fixture read from current package dir |
| MigrationTest | v10AddsSongTraits |     java.io.FileNotFoundException: schemas/com.aurix.studio.data.db.PrismDatabase/9.json (No such file or directory) | C | Room schema fixture read from current package dir |
| MigrationTest | v12AddsCanvasClips |     java.io.FileNotFoundException: schemas/com.aurix.studio.data.db.PrismDatabase/11.json (No such file or directory) | C | Room schema fixture read from current package dir |
| MigrationTest | v11AddsSongTags |     java.io.FileNotFoundException: schemas/com.aurix.studio.data.db.PrismDatabase/10.json (No such file or directory) | C | Room schema fixture read from current package dir |
| MigrationTest | v9AddsImportedHistoryApart |     java.io.FileNotFoundException: schemas/com.aurix.studio.data.db.PrismDatabase/8.json (No such file or directory) | C | Room schema fixture read from current package dir |
| MigrationTest | v8CountsSongsUnderTheirMainArtist |     java.io.FileNotFoundException: schemas/com.aurix.studio.data.db.PrismDatabase/7.json (No such file or directory) | C | Room schema fixture read from current package dir |
| MixWhyTest | everyRefusalInTheEngineSaysWhichReason |     java.util.NoSuchElementException: Collection contains no element matching the predicate. | B | Path list had no existing candidate after rebrand |
| MixWhyTest | theServiceTellsTheEngineWhichOfSingOrTogetherItWas |     java.util.NoSuchElementException: Collection contains no element matching the predicate. | B | Path list had no existing candidate after rebrand |
| RadioStartedNoticeTest | theRadioButtonsAskForIt |     java.io.FileNotFoundException: src/main/java/com/prism/music/ui/player/PlayerControls.kt (No such file or directory) | B | Test read pre-rebrand source path |
| ReorderListTest | noListDrawsArrowsAndEveryListShowsTheGrip |     java.io.FileNotFoundException: src/main/java/com/prism/music/ui/screens/PlayerYourWay.kt (No such file or directory) | B | Test read pre-rebrand source path |
| ReplaySectionsTest | noHistoryShowsTheEmptyPageOnly |     java.lang.AssertionError: the empty page: not seen in | G | Robolectric lazy-list measurement race; empty item never composed |
| SettingsBugs184Test | loadAheadOnMobileDatasInfoNamesTheRightPlace |     java.io.FileNotFoundException: src/main/java/com/prism/music/ui/screens/SettingsScreen.kt (No such file or directory) | B | Test read pre-rebrand source path |
| SettingsBugs184Test | theCoverFitChipsAreLabelled |     java.io.FileNotFoundException: src/main/java/com/prism/music/ui/screens/SettingsScreen.kt (No such file or directory) | B | Test read pre-rebrand source path |
| SettingsBugs184Test | aLookStepsLineComesFromTheStrings |     java.io.FileNotFoundException: src/main/java/com/prism/music/ui/screens/LookSettings.kt (No such file or directory) | B | Test read pre-rebrand source path |
| SettingsBugs184Test | theTranslationPlaceChipsAreLabelled |     java.io.FileNotFoundException: src/main/java/com/prism/music/ui/screens/SettingsScreen.kt (No such file or directory) | B | Test read pre-rebrand source path |
| SettingsDesignTest | everySearchLineOpensAGroupItsPageDraws |     java.io.FileNotFoundException: src/main/java/com/prism/music/ui/screens/settings/HomeLibraryPage.kt (No such file or directory) | B | Test read pre-rebrand source path |
| SettingsIndexTest | quickPicksFromIsWhereItsResultOpens |     java.io.FileNotFoundException: src/main/java/com/prism/music/ui/screens/SettingsScreen.kt (No such file or directory) | B | Test read pre-rebrand source path |
| SettingsIndexTest | speedDialYoursFirstOpensThePageItIsOn |     java.io.FileNotFoundException: src/main/java/com/prism/music/ui/screens/SettingsScreen.kt (No such file or directory) | B | Test read pre-rebrand source path |
| SettingsIndexTest | everyPageFileIsReadAndNoOldPageIsLeft |     java.io.FileNotFoundException: src/main/java/com/prism/music/ui/screens/SettingsScreen.kt (No such file or directory) | B | Test read pre-rebrand source path |
| SettingsIndexTest | noSettingIsListedTwice |     java.io.FileNotFoundException: src/main/java/com/prism/music/ui/screens/SettingsScreen.kt (No such file or directory) | B | Test read pre-rebrand source path |
| SettingsIndexTest | everyRowIsSearchable |     java.io.FileNotFoundException: src/main/java/com/prism/music/ui/screens/SettingsScreen.kt (No such file or directory) | B | Test read pre-rebrand source path |
| SettingsIndexTest | hiddenSettingsSayWhatToTurnOn |     java.io.FileNotFoundException: src/main/java/com/prism/music/ui/screens/SettingsScreen.kt (No such file or directory) | B | Test read pre-rebrand source path |
| SettingsIndexTest | findsBySynonymAndTitle |     java.io.FileNotFoundException: src/main/java/com/prism/music/ui/screens/SettingsScreen.kt (No such file or directory) | B | Test read pre-rebrand source path |
| SettingsIndexTest | everyGroupIsSearchable |     java.io.FileNotFoundException: src/main/java/com/prism/music/ui/screens/SettingsScreen.kt (No such file or directory) | B | Test read pre-rebrand source path |
| SettingsKitAdoptionTest | noPrivateSheetOfRowsIsLeft |     java.lang.NullPointerException | B | Source directory path used pre-rebrand package |
| SettingsMapTest | oldPlacesAreStillFound |     java.lang.AssertionError: expected:<[LOOKS, THEME_COLORS, TEXT_ICONS, PLAYER, LYRICS_SING, HOME_LIBRARY, TABS_MINI_PLAYER]> but was:<[]> | A | Stale search term "Customize Prism" |
| SettingsMapTest | everyRoutesSettingsCallSiteResolves |     java.lang.AssertionError: Call sites this test can't read (name the page by a constant's key): [MainActivity.kt: Routes.settings(com.aurix.studio.ui.screens.SettingsSection.LASTFM.key... | B | Call-site regex assumed pre-rebrand package prefix |
| SettingsMapTest | everyPageHasItsOwnFile |     java.lang.AssertionError: src/main/java/com/prism/music/ui/screens/settings/LooksPage.kt | B | Test reported pre-rebrand settings source path |
| SettingsPlacesTest | theListeningHeadingHasItsOwnStringInEveryLanguage |     java.io.FileNotFoundException: src/main/java/com/prism/music/ui/screens/settings/SettingsMap.kt (No such file or directory) | B | Test read pre-rebrand source path |
| SettingsReachTest | theAllowListSaysWhatIsTrue |     java.io.FileNotFoundException: src/main/java/com/prism/music/data/prefs/Settings.kt (No such file or directory) | B | Test read pre-rebrand source path |
| SettingsReachTest | theCodeIsReadWhole |     java.io.FileNotFoundException: src/main/java/com/prism/music/data/prefs/Settings.kt (No such file or directory) | B | Test read pre-rebrand source path |
| SettingsReachTest | thePlayersOwnListAgrees |     java.io.FileNotFoundException: src/main/java/com/prism/music/data/prefs/Settings.kt (No such file or directory) | B | Test read pre-rebrand source path |
| SettingsReachTest | aNewKeyWithoutAHomeIsReported |     java.io.FileNotFoundException: src/main/java/com/prism/music/data/prefs/Settings.kt (No such file or directory) | B | Test read pre-rebrand source path |
| SettingsReachTest | everyStoredSettingHasExactlyOneHome |     java.io.FileNotFoundException: src/main/java/com/prism/music/data/prefs/Settings.kt (No such file or directory) | B | Test read pre-rebrand source path |
| SettingsReachTest | everyLookSettingIsResetByThePageThatHoldsIt |     java.io.FileNotFoundException: src/main/java/com/prism/music/data/prefs/Settings.kt (No such file or directory) | B | Test read pre-rebrand source path |
| SettingsWords1885Test | theNewNames |     org.junit.ComparisonFailure: expected:<[Prism] Music> but was:<[Aurix.Studio] Music> | A | Stale Prism UI text expectation |
| SingleTapKeepsQueueTest | recognizedHistoryRowsKeepTheQueue |     java.lang.AssertionError: expected source file app/src/main/java/com/prism/music/ui/screens/RecognizeScreens.kt | B | Test expected pre-rebrand source path |
| SingleTapKeepsQueueTest | tvSearchSongsKeepTheQueue |     java.lang.AssertionError: expected source file app/src/main/java/com/prism/music/ui/tv/TvBrowsePages.kt | B | Test expected pre-rebrand source path |
| SingleTapKeepsQueueTest | libraryHistoryAndSearchKeepTheQueue |     java.lang.AssertionError: expected source file app/src/main/java/com/prism/music/ui/screens/LibraryScreen.kt | B | Test expected pre-rebrand source path |
| SingleTapKeepsQueueTest | exploreMoodsAndCollectionKeepTheQueue |     java.lang.AssertionError: expected source file app/src/main/java/com/prism/music/ui/screens/ExploreScreen.kt | B | Test expected pre-rebrand source path |
| SingleTapKeepsQueueTest | artistAndBrowseSongsKeepTheQueue |     java.lang.AssertionError: expected source file app/src/main/java/com/prism/music/ui/screens/ArtistScreen.kt | B | Test expected pre-rebrand source path |
| SingleTapKeepsQueueTest | homeCardsAndTilesKeepTheQueue |     java.lang.AssertionError: expected source file app/src/main/java/com/prism/music/ui/screens/HomeScreen.kt | B | Test expected pre-rebrand source path |
| SmartEditorInfoTest | theEditorUsesThem |     java.io.FileNotFoundException: src/main/java/com/prism/music/ui/components/SmartEditor.kt (No such file or directory) | B | Test read pre-rebrand source path |
| SmoothScrollingTest | theRowIsOnThePerformanceCardAndTogglesTheSetting |     java.lang.AssertionError: Failed: assertExists. | A | Stale "while Prism is open" info-text expectation |
| SoundQualityPageTest | oldLinksLandOnTheirGroups |     java.io.FileNotFoundException: src/main/java/com/prism/music/ui/player/NowPlaying.kt (No such file or directory) | B | Test read pre-rebrand source path |
| SpeakersTvsBrowserPageTest | theOldRoutesAndSearch |     java.io.FileNotFoundException: src/main/java/com/prism/music/ui/screens/settings/SpeakersTvsBrowserPage.kt (No such file or directory) | B | Test read pre-rebrand source path |
| TabsMiniPlayerPageTest | drawsInDark |     java.lang.AssertionError: expected:<[Navigation bar › Style, Navigation bar › Labels, Navigation bar › Height, Navigation bar › Background, Navigation bar › The tab you're on, Navigat... | A | Stale Prism UI text expectation |
| TabsMiniPlayerPageTest | drawsAtLargeTextWithNothingCutOff |     java.lang.AssertionError: expected:<[Navigation bar › Style, Navigation bar › Labels, Navigation bar › Height, Navigation bar › Background, Navigation bar › The tab you're on, Navigat... | A | Stale Prism UI text expectation |
| TabsMiniPlayerPageTest | theTabsListStillTicksMovesAndRenames |     java.lang.AssertionError: no row "Open Prism on" in Tabs: [Shelf, Open Aurix.Studio on] | A | Stale Prism UI text expectation |
| TabsMiniPlayerPageTest | theRowsAreTheirTypesAndSayTheirValues |     java.lang.AssertionError: no row "Open Prism on" in Tabs: [Home, Open Aurix.Studio on] | A | Stale Prism UI text expectation |
| TabsMiniPlayerPageTest | drawsInLight |     java.lang.AssertionError: expected:<[Navigation bar › Style, Navigation bar › Labels, Navigation bar › Height, Navigation bar › Background, Navigation bar › The tab you're on, Navigat... | A | Stale Prism UI text expectation |
| TabsMiniPlayerPageTest | theGroupsAndRowsAreTheLedgersWithinTheBudgets |     java.lang.AssertionError: expected:<[Navigation bar › Style, Navigation bar › Labels, Navigation bar › Height, Navigation bar › Background, Navigation bar › The tab you're on, Navigat... | A | Stale Prism UI text expectation |
| TabsMiniPlayerPageTest | drawsInPerformanceMode |     java.lang.AssertionError: expected:<[Navigation bar › Style, Navigation bar › Labels, Navigation bar › Height, Navigation bar › Background, Navigation bar › The tab you're on, Navigat... | A | Stale Prism UI text expectation |
| TextIconsPageTest | everyExampleChoiceIsAPickRowAndTheRestAreTheirTypes |     org.junit.ComparisonFailure: expected:<[Prism]'s own> but was:<[Aurix.Studio]'s own> | A | Stale Prism UI text expectation |
| TextIconsPageTest | iconRowsChangeWhatIsSaved |     java.lang.AssertionError: no row "Restart Prism to see them" in Icons: [Icon style, Icon pack, Icon weight, Likes as stars, App icon, Restart Aurix.Studio to see them] | A | Stale Prism UI text expectation |
| TextIconsPageTest | resetThisPageListsTheChangesAndPutsThemBack |     java.lang.AssertionError: expected:<[Font: System → Prism's own, Icon style: Filled → Outline, Songs' covers: Circle → Rounded, Square video covers: Off → On]> but was:<[Font: System ... | A | Stale Prism UI text expectation |
| ThemeColorsPageTest | theLightRowsChangeTheirSettings |     java.lang.AssertionError: Prism in [Aurix.Studio, Sunset, Ocean, Aurora, Forest, Ember, Candy, Neon, Ice, Gold, Silver, Color-blind safe, Holiday, From the cover, White, Your own] | A | Stale Prism UI text expectation |
| ThemeColorsPageTest | withDefaultsItIsFiveGroupsOfKitRows |     org.junit.ComparisonFailure: expected:<[Prism]> but was:<[Aurix.Studio]> | A | Stale Prism UI text expectation |
| TourAnchorsTest | everyAnchorIsAttachedExactlyOnce |     java.lang.AssertionError: Each anchor goes on its control once: | B | Source scan root used pre-rebrand package |
| VideoPreviousTest | thePlaybackServiceSwapsOnlyWithReplaceKeepingOrder |     java.io.FileNotFoundException: src/main/java/com/prism/music/playback/PlaybackService.kt (No such file or directory) | B | Test read pre-rebrand source path |
| SelfTestTest | theSongIsAKnownOne |     java.io.FileNotFoundException: src/test/java/com/prism/music/WordLyricsLiveTest.kt (No such file or directory) | B | Test read pre-rebrand source path |
| OutputTrackTest | prismsOwnCodeReachesTheRecorderOnlyByNameInDebugBuilds |     java.io.FileNotFoundException: src/main/java/com/prism/music/playback/OutputTap.kt (No such file or directory) | B | Test read pre-rebrand source path |
| AutoRecentSearchesTest | openingOneRunsThatSearch |     java.io.FileNotFoundException: src/main/java/com/prism/music/playback/MediaTree.kt (No such file or directory) | B | Test read pre-rebrand source path |
| CanvasMenuTest | theNewRowsSitBesideCanvasInPlaying |     org.junit.ComparisonFailure: expected:<[Prism] Canvas> but was:<[Aurix.Studio] Canvas> | A | Stale Prism UI text expectation |

### Fixes applied (commit `75fee7e2` and follow-up)
- **B (51):** updated test source/resource path strings from `com/prism/music` to `com/aurix/studio` in 28 test/helper files; also corrected two package-prefix regexes in `SettingsMapTest` and the pre-rebrand package in `MigrationTest`'s fixture directory. No test was removed and no assertion was weakened. Class names such as `PrismTheme`, `PrismIcons`, `PrismDatabase`, comments, and the historical `app/schemas/com.prism.music.data.db.PrismDatabase/*.json` migration fixtures were deliberately preserved.
- **A (25):** updated stale expected UI text to the rebranded resource values (`Aurix.Studio`, `Aurix.Studio's own`, `Open Aurix.Studio on`, `Restart Aurix.Studio to see them`, `brought into aurix.studio`, and `Customize Aurix.Studio` as the search term) in 10 test files, including `SmoothScrollingTest`'s info text.
- **C (6):** `MigrationTest.schemaDir` now reads the historical exported schemas under `com.prism.music.data.db.PrismDatabase` (versions 1–13) instead of the current package directory that only holds `13.json`. This restores real v7→v13 migration coverage rather than skipping it.
- **G (1):** `ReplaySectionsTest.noHistoryShowsTheEmptyPageOnly` — `ReplayContent`'s `produceState` loads the empty replay result asynchronously; under Robolectric the LazyColumn kept its initial three items (header, chips, loading slot) until remeasured, so the `EmptyState` node never entered semantics and the 20s wait expired. The populated-page helper in the same class already nudges the list with `performScrollToIndex(0)` for exactly this reason. The test now calls the same `nudgeList()` helper before waiting; no arbitrary sleep or timeout increase was added, the assertion is unchanged, and production behavior is unaffected (other tests in the class exercise the loaded/empty branches successfully).
- **E (6):** lock-screen golden images still need to be refreshed from CI-generated `app/build/lockscreen/look/off-*.png` after confirming the only change is the intentional `prism_sample` rebrand text; until then these pixel comparisons are not claimed fixed.
- **Workflow:** build, unit tests, and lint all use `if: ${{ !cancelled() }}`; verification reports (including XML and generated lock-screen renderings) upload with `if: ${{ !cancelled() }}` and `if-no-files-found: warn`; debug APK locate/upload require `!cancelled()` plus a successful `assembleDebug`. Production release workflow untouched; no signing secrets in CI.
