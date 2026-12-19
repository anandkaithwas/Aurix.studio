# AURIX Studio — Next Steps (Prioritized)

This roadmap is execution-oriented. Do not mark items complete without evidence (command output, commit, test result, or device note).

## Priority 1 — Build environment (blocker)
- [x] Confirm host toolchain availability (`java -version`, `javac -version`, `echo $JAVA_HOME`) — initially missing.
- [x] Install/configure a compatible JDK (Termux `openjdk-21` 21.0.13.1 installed; CI parity with JDK 21).
- [x] Set `JAVA_HOME` for shell (`$PREFIX/lib/jvm/java-21-openjdk`) and confirm `java`/`javac` work.
- [ ] Install/configure Android SDK (`ANDROID_HOME`/`ANDROID_SDK_ROOT` or `local.properties`), required platform/build-tools for compile SDK 37 / AGP. **Not practical on current device (~15G free, no SDK). Prefer GitHub Actions or external SDK.**
- [x] Verify Gradle wrapper: `./gradlew --version` (PASS with JAVA_HOME set).
- [x] Record exact environment versions/results in `docs/DEVELOPMENT_LOG.md`.

## Priority 2 — AI DJ verification (current main feature)
- [ ] Build debug APK: `./gradlew :app:assembleDebug`. *(blocked locally: SDK location not found; run in CI/external-SDK env)*
- [ ] Run unit tests: `./gradlew :app:testDebugUnitTest`. *(blocked locally: SDK location not found)*
- [ ] Run lint: `./gradlew :app:lintDebug`. *(blocked locally: SDK location not found)*
- [ ] Fix real failures only; keep changes minimal and documented.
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
