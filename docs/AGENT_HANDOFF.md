# AURIX Studio — Agent Handoff

This file is the entry point for any future AI coding agent or developer session.

## Mandatory startup sequence (do this before changing anything)
1. **Read `docs/PROJECT_STATUS.md` first** (current truth / blockers / release state).
2. **Read `docs/DEVELOPMENT_LOG.md`** (what was done, what was verified, what was not).
3. **Read `docs/NEXT_STEPS.md`** (prioritized backlog).
4. **Inspect Git state before work:**
   - `git branch --show-current`
   - `git status`
   - `git log --oneline --max-count=10`
   - `git remote -v`
   - confirm local vs `origin/main` when relevant (`git rev-parse HEAD origin/main`)
5. **Inspect actual source/config before assuming behavior** (do not trust old chat summaries).
6. **Verify whether previous blockers are resolved** (especially JDK/`JAVA_HOME`, Android SDK/`ANDROID_HOME` or `ANDROID_SDK_ROOT`, Gradle wrapper execution).
7. **Continue from the highest-priority unfinished task** in `docs/NEXT_STEPS.md` unless the user gives an explicit higher-priority instruction.
8. **After completing a meaningful milestone, update docs** (`PROJECT_STATUS.md`, `DEVELOPMENT_LOG.md`, `NEXT_STEPS.md`, and this file if workflow changed), then commit/push only when authorized.
9. **Never claim a build or test passed without executing it.** Report the exact command and result.
10. **Never overwrite user modifications or push directly to `main` without explicit authorization.** Do not force-push, reset, discard, or rewrite history.

## Required session rule
**At the beginning of every new development session, read the project handoff documentation. At the end of every meaningful development session, update the documentation, commit the progress and push it to GitHub when authorized.**

## Current project snapshot (verified 2026-12-19)
- **Repo:** https://github.com/anandkaithwas/Aurix.studio
- **App ID / namespace:** `com.aurix.studio`
- **Phase 3 branch:** `dev/build-env-setup` (PR #6 OPEN, unmerged; base `main`). `main` remains at `e0a3050e`.
- **No production release created.**
- **Verification environment:** JDK 21 + GitHub Actions `ubuntu-latest`; local Gradle tasks cannot complete here (aarch64 host vs x86-64 `aapt2`, KSP snapshot error). Trust CI results, not local Gradle.
- **Latest work:** `caee16ce` / `c7637991` fixed all 121 production lint errors; `bbdeac94` / `75fee7e2` fixed 83 of 89 original unit-test failures. Remaining: six lock-screen golden pixel comparisons pending CI render inspection.

### AI DJ status (accurate)
- Dedicated AI DJ screen is integrated on `main` (commits `0bd24a90`, `e0a3050e`; original screen commit `346e8c9a`).
- Files: `app/src/main/java/com/aurix/studio/ui/screens/AiDjScreen.kt`, `app/src/main/java/com/aurix/studio/ui/Nav.kt` (`Routes.AI_DJ`), `app/src/main/java/com/aurix/studio/MainActivity.kt` (route registration), `app/src/main/java/com/aurix/studio/ui/screens/HomeScreen.kt` (Home entry).
- **Static inspection confirms** the screen is a control/status interface wired to existing DJ functionality (`DjMode`, `PlayerConnection.setDjMode`, `PlaybackService` DJ collectors/resequence/scan, `Settings.djFlow`, queue state). It is **not** a newly developed AI mixing engine.
- **Not runtime-verified:** actual device behavior, build/test/lint, navigation/playback on hardware.

### Known blocker
- Local Gradle tasks remain unusable on this device for native-binary reasons (see snapshot). CI is authoritative; do not mark checks green without the actual GitHub Actions job result.
- Lock-screen goldens were refreshed after CI pixel analysis proved renderer drift only; all six pass. The remaining known flake is `CastNoRunAheadTest.withoutPrepareGateDisablingAudioRunsAheadThroughTheQueue` (timing-sensitive Robolectric/ExoPlayer wait; stage varies between runs).

## Safe working rules
- Prefer a dedicated branch for changes; do not commit directly to `main` unless explicitly authorized.
- For code changes, run relevant verification (`./gradlew --version`, `:app:assembleDebug`, `:app:testDebugUnitTest`, `:app:lintDebug` as applicable) before claiming success.
- Keep AURIX identity (`com.aurix.studio`, package/branding) intact; preserve upstream Prism attribution/GPL notices.
- Do not commit secrets (keystores, passwords, API keys, tokens, local.properties credentials, signing files).
- Do not stage/push build outputs (`build/`, `*.apk`, `*.aab`, `*.jks`, `*.keystore`).
- Do not merge PRs automatically. Do not publish releases without explicit authorization.

## How to persist progress
- Use `scripts/save-progress.sh` for documentation-only checkpoints (it stages only the four docs files by design).
- For non-doc code milestones, use a normal, scoped commit on a dedicated branch; update docs in the same or follow-up commit.
- When handing off, record: branch/commit, what changed, what was executed, what failed/blocked, and the next command/task.
