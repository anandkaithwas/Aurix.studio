# AURIX Studio — Project Status

**Last updated:** 2026-12-19 (UTC, repository-verified checkpoint)

## Project identity
- **Project name:** AURIX Studio
- **Repository:** https://github.com/anandkaithwas/Aurix.studio
- **Application ID / namespace:** `com.aurix.studio` (verified in `app/build.gradle.kts`)
- **Version (current source):** `versionName 1.8.9`, `versionCode 71` (`app/build.gradle.kts`)
- **Upstream base:** Prism (`https://github.com/Yigder/Prism`) — AURIX Studio is a fork/rebrand with AURIX-specific hardening.

## Purpose and current functionality (from source/docs)
AURIX Studio is a native Android YouTube Music client for phones/TVs (Kotlin + Jetpack Compose/Material 3, Media3/ExoPlayer, Room/DataStore, NewPipe Extractor, etc.). Core user-facing functionality present in the codebase includes:
- YouTube Music browsing/search/playback, queue management, lyrics, downloads/offline behavior, local audio support.
- Player features (mix/crossfade, Sing, DJ mode sequencing/prescan, media session/notification integration).
- Android TV support, widgets, Android Auto surfaces, backup/restore, settings.
- AURIX-specific hardening work (documented): release workflow hardening, in-app updater verification hardening, upstream sync workflow hardening, branding/docs updates.

## Current Git state (verified)
- **Branch:** `main`
- **Local HEAD:** `e0a3050e60bf599ecc8c49dd36f92dcdd17a67a5` (`e0a3050e`)
- **origin/main:** `e0a3050e60bf599ecc8c49dd36f92dcdd17a67a5` (same as local)
- **Working tree:** clean (no uncommitted changes at verification time)
- **This checkpoint branch:** `docs/project-progress-checkpoint` (documentation-only persistence branch)

## Development status
- **AI DJ screen integrated on main and pushed.** (confirmed by commits + source inspection)
- **No production release created.** (no release task performed in this environment; no release claim)
- **Build/unit tests/lint NOT executed in this environment** due missing toolchain (see below). CI/toolchain verification is still required.

## Completed features / milestones (verified)
- `477d6c1d` — *Add automated upstream sync and release workflows for Aurix.Studio* (workflows added).
- `0bd24a90` — *Add dedicated AI DJ control screen and Home entry point* (cherry-picked onto main; original source commit `346e8c9aaff1fd7d349c21daecb4dd7670ae13f8`).
- `e0a3050e` — *feat: localize AI DJ screen strings*.
- Earlier rebrand commits present (`86f94dfd`, `8acb5896`, `0122764e` etc.).

## AI DJ integration (accurate, code-inspected)
**Statically verified (source inspection):**
- Dedicated screen exists: `app/src/main/java/com/aurix/studio/ui/screens/AiDjScreen.kt`.
- Home entry point exists: `HomeScreen.kt` adds AI DJ `RoundAction` (turntable icon) navigating to `Routes.AI_DJ`.
- Route exists: `Routes.AI_DJ = "ai_dj"` in `app/src/main/java/com/aurix/studio/ui/Nav.kt`.
- NavHost registration exists: `MainActivity.kt` registers `composable(Routes.AI_DJ) { ... AiDjScreen(bottomPadding) }`.
- Screen is connected to existing DJ functionality (control/status interface):
  - Reads `c.dj.on`, `c.dj.progress`, `c.player.queue`, `c.player.currentSong`, `c.settings.flow`.
  - Toggle calls `PlayerConnection.setDjMode(...)` (`AiDjScreen.kt` -> `PlayerConnection.kt`), which updates `DjMode`.
  - `PlaybackService` collects `dj.on/rescan/newSets` and `settings.djFlow` to run `djAhead()/djNewSet()/resequence()` using `DjSequencer`/`MixTempo`.
  - Rescan/mobile-data rescan call `DjMode.rescan(...)`.
  - Energy chips call `Settings.setDjFlow(...)`.
- It is **not** a newly developed AI mixing engine; it is a dedicated UI control/status surface over existing DJ mode/sequencing logic.
- Strings are resource-backed (`dj_screen_*`) and present in `values/` + locale `values-*` folders (fallback presence verified). Non-English locale values are currently English fallback text.

**Not runtime-verified in this session:**
- Actual on-device navigation behavior, playback transitions, DJ scan/mix quality, and UI on OPPO F27 Pro+ 5G.

## Features currently under development / next candidates
- AI DJ UX/integration polish (safe, real-functionality-only): “New DJ set / reshuffle” action (`DjMode.newSet()` exists), optional per-track key/BPM/status badges, direct queue/player navigation, better progress/accessibility.
- Upstream sync review (repo is historically behind upstream; see prior assessment notes in log/handoff).
- CI/build verification for the AI DJ cherry-pick and hardening changes.

## Known bugs / limitations
- **Build/tests/lint blocked in this environment:** `./gradlew --version`, `:app:assembleDebug`, `:app:testDebugUnitTest`, `:app:lintDebug` could not run because `JAVA_HOME` is unset and `java` is not on PATH. Android SDK also not configured (`ANDROID_HOME` unset).
- AI DJ screen: `trp` import is unused in `AiDjScreen.kt` (minor lint risk; not verified by lint run).
- AI DJ screen shows the full queue as “Upcoming set” (includes current item) — wording/UX may need refinement.
- Locale `dj_screen_*` strings are English fallback text in non-English locale files (resource keys exist; translations not localized).
- No new automated UI test added for AI DJ screen navigation.
- Broader DJ hardening branches exist remotely but were intentionally not merged (to avoid unrelated/risky changes).

## Build environment requirements
- **JDK:** required. CI workflow uses Temurin JDK 21 (`.github/workflows/build-release.yml`); local install must set `JAVA_HOME` and provide `java`/`javac`.
- **Android SDK:** required for Android Gradle tasks (`ANDROID_HOME`/`ANDROID_SDK_ROOT`, platform/build-tools for compile SDK 37 / AGP setup).
- **Gradle:** use project wrapper (`./gradlew`), Gradle 9.8.0.
- **Network:** needed for dependency resolution/first build and upstream sync checks.

## Outstanding security / release issues (known)
- Production signing secrets/cert pin are not available in this local environment (must be configured in GitHub secrets for real releases).
- In-app updater checksum enforcement depends on release checksum asset publication (workflow now publishes checksum asset; older releases may lack it).
- Upstream is significantly ahead historically (prior assessment: 179 commits behind `upstream/main` at earlier checkpoint) — requires careful batched merge/review.
- Sensitive permissions remain because they map to features; device/feature review still needed before any removal.
- Some legacy “Prism” user-visible strings may remain in locales; needs deliberate branding sweep + QA.

## Release status
- **No production release created.**
- No tag/release published by this session.
- Previous hardening made release flow fail-closed for missing signing and added checksum publication/verification logic (code/workflow changes; not release-executed here).

## Immediate next development priorities
1. Install/configure JDK + Android SDK; run `./gradlew --version`, assembleDebug, unit tests, lint.
2. Run/fix AI DJ verification issues (including unused import/lint findings) and test on device (OPPO F27 Pro+ 5G).
3. Small safe AI DJ enhancements only when wired to real functionality (reshuffle/new set, queue/player navigation).
4. Upstream sync in reviewed batches via PR workflow; keep Aurix identity/signing/update hardening.
5. Prepare release only after CI/device QA and signing secrets/cert pin verification.
