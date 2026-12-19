# AURIX Studio — Next Steps (Prioritized)

This roadmap is execution-oriented. Do not mark items complete without evidence (command output, commit, test result, or device note).

## Priority 1 — Build environment (resolved via CI)
- [x] Confirm host toolchain availability and install JDK 21 (Termux `openjdk-21` 21.0.13.1).
- [x] Verify Gradle wrapper: `./gradlew --version` (PASS with JDK 21).
- [x] Install SDK cmdline-tools/platform 37/build-tools 36 to a gitignored temp path; local `aapt2` still cannot run (x86-64 binary on an aarch64 host) and KSP snapshot errors remain. **Use GitHub Actions (ubuntu-latest) for authoritative assemble/test/lint.**
- [x] Dedicated CI workflow `.github/workflows/android-ci.yml`: independent build, unit-test and lint steps, report upload even on test failure, debug APK upload only when `assembleDebug` succeeds.

## Priority 2 — Phase 3 stabilization (in progress)
- [x] Reconcile the original 89 unit-test failures (25 stale text, 51 stale paths, 6 migration fixtures, 6 lock-screen goldens, 1 Robolectric list race); fixes in `75fee7e2`/`bbdeac94`.
- [x] Fix all 121 production lint Error findings (`c7637991`); no rules disabled and no blanket suppressions.
- [x] Verify the final CI run (`50509317959` at `9ceee8f9`): build PASS, **lint 0 errors**, unit tests 3912/1 failed/13 skipped (sole failure: pre-existing `CastNoRunAheadTest` timing flake, documented in DEVELOPMENT_LOG).
- [x] Compare CI-generated `app/build/lockscreen/look/off-*.png` with committed goldens: diffs were 63–116 pixels (0.02–0.04%), largest cluster 2 px, zero strong deltas — renderer/font drift, not a layout regression. Goldens refreshed in `06bf052e`; all six lock-screen tests pass in run `50509317959`.
- [ ] Investigate the `CastNoRunAheadTest` timing flake (Robolectric looper/ExoPlayer scheduling; failing stage varies run to run) without weakening its assertions.
- [ ] Finalize docs and PR #6 description with exact run IDs, step statuses, exit codes and test counts; leave PR #6 OPEN/unmerged.
- [ ] Static sanity checks already done (re-verify after fixes): AI DJ route/nav/Home entry, toggle/rescan/flow wiring.
- [ ] Manual device test on OPPO F27 Pro+ 5G:
  - [ ] Launch app, open AI DJ from Home, back/forward navigation.
  - [ ] Enable/disable DJ with <2 and >=2 queue items.
  - [ ] Start/stop playback, next/prev/seek, queue add/remove/reorder.
  - [ ] Rescan / allow-mobile-data path (only when appropriate).
  - [ ] Energy flow switching persistence.
  - [ ] Rotation/resize, dark/light theme, TalkBack/accessibility pass.

## Priority 3 — AI DJ improvements (only real integrations)
- [ ] Evaluate/add **New DJ set / Reshuffle** action wired to existing `DjMode.newSet()` (and confirm PlaybackService handling).
- [ ] Consider per-track key/BPM/scan state badges using existing `MixTempo`/DJ analysis data (no fake values).
- [ ] Add direct queue/player navigation from AI DJ screen if UX needs it.
- [ ] Improve progress indicator (scan count/keyed/waiting states already available via `DjProgress`).
- [ ] Accessibility pass: content descriptions/focus order/touch targets/labels.
- [ ] Add/adjust tests for AI DJ navigation/state where feasible.

## Priority 4 — Security and upstream maintenance
- [ ] Review hardening changes on `development/aura-code-hardening` (release/signing/updater/sync/docs) and merge via PR after CI.
- [ ] Validate sync workflow behavior on GitHub (PR creation, conflict issue path, package migration).
- [ ] Validate release workflow on GitHub with real secrets (`KEYSTORE_*`, `RELEASE_CERT_SHA256`) and tag flow.
- [ ] Confirm updater checksum asset (`Aurix.Studio.sha256`) is published and verified by app.
- [ ] Audit backup/privacy rules and sensitive permissions against actual feature usage.
- [ ] Plan upstream Prism merge in small batches (security/playback fixes first; preserve `com.aurix.studio` identity).

## Priority 5 — Release readiness
- [ ] Regression test playback, queue, DJ mode, downloads, Android Auto/TV, widgets, backup/restore.
- [ ] Verify signed release install/upgrade on real device.
- [ ] Verify update flow from previous Aurix build (signature/checksum/package checks).
- [ ] Prepare release notes/changelog and PR(s) for merge to `main`.
- [ ] Only create/publish release after explicit authorization.

## Working rule
After every meaningful session: update docs (`PROJECT_STATUS.md`, `DEVELOPMENT_LOG.md`, `NEXT_STEPS.md`, `AGENT_HANDOFF.md`), run `scripts/save-progress.sh` (or equivalent safe manual steps), and push/PR only when authorized.
