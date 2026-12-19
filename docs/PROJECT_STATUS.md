# AURIX Studio — Project Status

**Last updated:** 2026-12-19 (UTC, Phase 3.5 lint-remediation checkpoint; CI results recorded in DEVELOPMENT_LOG.md)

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
- **Active branch:** `dev/build-env-setup` (Phase 3 stabilization work; PR #6 head). `main` remains at `e0a3050e` and was never modified.
- **PR #6:** OPEN and unmerged (`dev/build-env-setup` → `main`).
- **Latest code commits:** `9ceee8f9` (split kotlin/androidx OptIn correctly), `56d849ee`, `4dfe97bf` (combined file/declaration Media3 opt-ins), `caf79a71` (annotation-form `@UnstableApi` opt-ins), `2f1b029f` (merge duplicate `@OptIn` annotations), `06bf052e` (per-declaration Media3 opt-ins + refreshed lock-screen goldens), `caee16ce` (helper type fix), `c7637991` (121 production lint errors remediated), `bbdeac94` (Phase 3.1 failure analysis), `75fee7e2` (rebrand expectations + independent CI steps).
- **Working tree:** clean at the time of the code commits; documentation updates are applied separately via `scripts/save-progress.sh`.
- **Never done:** direct push to `main`, force-push, merge, release creation, or publishing APKs outside CI artifacts.

## Development status
- **AI DJ screen integrated on main and pushed** (commits `0bd24a90`, `e0a3050e`); statically verified.
- **No production release created.** No tag, signing, or release workflow run by this work.
- **Phase 3.1:** 89 original unit-test failures were classified and reconciled: stale branding (25), stale source/resource paths (51), Room migration fixtures (6), lock-screen goldens (6), Robolectric lazy-list measurement (1). Fixes for all but the golden comparisons are in `75fee7e2`/`bbdeac94`.
- **Phase 3.5:** all 121 production lint Error findings from the `75fee7e2` report were fixed at root cause (no lint rule disabled, no blanket suppression). Final verification (run `50509317959`, commit `9ceee8f9`): `:app:lintDebug` **0 errors** (404 warnings remain, exit 0), `:app:assembleDebug` **success** (debug APK artifact `17319108144`), `:app:testDebugUnitTest` **3912 tests, 1 failed, 13 skipped** — the sole failure is the pre-existing timing flake `CastNoRunAheadTest.withoutPrepareGateDisablingAudioRunsAheadThroughTheQueue` (different failing stage across runs; passed at `75fee7e2`). All six lock-screen golden tests pass after the justified refresh (renderer/font anti-aliasing drift only: max 2-pixel clusters, zero strong deltas).
- **Local toolchain limitation:** JDK 21 is installed and Gradle starts, but this host is `aarch64` while the installed Linux Android build-tools are x86-64 (`aapt2` cannot execute, "exec format error"), and KSP reports an incremental-snapshot error. Therefore local `:app:assembleDebug`, `:app:testDebugUnitTest`, and `:app:lintDebug` cannot complete here; **GitHub Actions on ubuntu-latest is the authoritative verification environment**.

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
- **Android SDK missing locally (current blocker):** `:app:assembleDebug`, `:app:testDebugUnitTest`, `:app:lintDebug` all fail with `SDK location not found` (no `ANDROID_HOME`/`ANDROID_SDK_ROOT`, no `local.properties`).
- **JDK/toolchain constraint (resolved):** JDK is now installed (`openjdk-21` via Termux pkg), but `JAVA_HOME` must be set per shell (`$PREFIX/lib/jvm/java-21-openjdk`) because it is not globally configured.
- AI DJ screen: `trp` import is unused in `AiDjScreen.kt` (minor lint risk; not verified by lint run).
- AI DJ screen shows the full queue as “Upcoming set” (includes current item) — wording/UX may need refinement.
- Locale `dj_screen_*` strings are English fallback text in non-English locale files (resource keys exist; translations not localized).
- No new automated UI test added for AI DJ screen navigation.
- Broader DJ hardening branches exist remotely but were intentionally not merged (to avoid unrelated/risky changes).

## Build environment requirements / findings (Phase 2)
- **JDK (verified):** OpenJDK 21.0.13.1 installed via Termux `pkg install openjdk-21` (aarch64). `java`/`javac` available at `$PREFIX/bin`; JDK home: `$PREFIX/lib/jvm/java-21-openjdk`.
- **JAVA_HOME (required per shell):** `export JAVA_HOME="$PREFIX/lib/jvm/java-21-openjdk"` and `export PATH="$JAVA_HOME/bin:$PATH"`.
- **Gradle (verified):** wrapper `gradle-9.8.0` works (`./gradlew --version` succeeded; Kotlin 2.4.10, Groovy 4.0.33, Launcher JVM 21.0.13.1).
- **Android SDK (partial, local):** cmdline-tools, platform 37 and build-tools 36 were installed under a private temp path and referenced by a gitignored `local.properties`; the x86-64 `aapt2` binary cannot run on this aarch64 host, so full Gradle tasks cannot complete locally.
- **Minimum SDK components needed (inferred from project config):** Android platform for `compileSdk 37` (API 37), matching build-tools (AGP will request; install latest compatible via cmdline-tools), platform-tools, and cmdline-tools; JDK 21+. Do **not** install emulator/system images.
- **Storage constraint:** the same device has limited space; all SDK components were installed into a temp path (never committed).
- **Practical device-compatible alternative:** use GitHub Actions (Ubuntu runner) for reproducible assemble/test/lint with `actions/setup-java` + `android-actions/setup-android` (or equivalent), or connect a pre-provisioned external SDK path via `local.properties`/`ANDROID_HOME`; avoid emulator images.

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
1. Use a configured Android SDK environment (preferred: GitHub Actions / external SDK) and run `:app:assembleDebug`, `:app:testDebugUnitTest`, `:app:lintDebug` with JDK 21; record real results.
2. Run/fix AI DJ verification issues (including unused import/lint findings) and test on device (OPPO F27 Pro+ 5G).
3. Small safe AI DJ enhancements only when wired to real functionality (reshuffle/new set, queue/player navigation).
4. Upstream sync in reviewed batches via PR workflow; keep Aurix identity/signing/update hardening.
5. Prepare release only after CI/device QA and signing secrets/cert pin verification.
