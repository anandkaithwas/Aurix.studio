# Aurix.Studio

Android music player for phones and TV, based on the open-source app Prism (GPL-3.0). Kotlin, Jetpack Compose, Media3,
Room, DataStore. Package `com.aurix.studio`. Android 8+ (minSdk 26).

## Check the branch first

- `aurix-rebrand-complete` is the working branch: no Spotify or Discord, suggestions limited by language, and `main`'s AI DJ
  work joined in (20 December 2026). There is one AI DJ screen, `ui/screens/DjScreen.kt`.
- `main` still has the Spotify and Discord code. Don't build on it, and don't merge it in without checking for both.
- `dev/build-env-setup` has lint fixes and a newer CI workflow that aren't joined yet.

Say which branch you are on before changing anything. Don't merge one into another unless asked.
If `docs/AGENT_HANDOFF.md` exists on the branch, read it and `docs/NEXT_STEPS.md` too.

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
`scripts/rerun-failed-tests.sh` does that, and so does the "Build check" workflow (this branch and `fix/**`).

## Where things are

| Area | Place in `app/src/main/java/com/aurix/studio/` |
|---|---|
| Wiring of all classes, by hand (no Hilt or Dagger) | `AppContainer.kt` |
| Playback, DJ mode, Sing, Android Auto | `playback/` |
| YouTube Music requests and parsing | `data/innertube/`, `data/stream/` |
| Lyrics | `data/lyrics/` |
| Suggestions and their language rule | `data/foryou/`, `data/lang/` |
| Database | `data/db/`, schemas in `app/schemas/` |
| Screens, theme, TV | `ui/`, `ui/theme/`, `ui/tv/` |

## Product rules from the owner

- No Spotify or Discord: no code, text, icon, widget or link. The one exception is `data/RetiredAccounts.kt`, which cleans up
  after old versions.
- Suggest only Hindi, Bhojpuri, Punjabi and Haryanvi music. Other languages appear only when searched for. Search, the
  library, playlists and history are never filtered.
- Visible text says Aurix.Studio, never Prism. Internal class names such as `PrismTheme` and `PrismDatabase` stay.
- Keep the credit to Prism and the GPL text on the licences page and in the README: the licence requires it.

## Rules that must not break

- A database change needs a version bump, a migration and its schema file. Never drop user data.
- Text goes in `values/strings.xml` and every `values-*/strings.xml`, with the same placeholders.
- Don't turn on code shrinking for the normal release: NewPipe Extractor and Rhino need reflection.
- A new library needs a GPL-compatible licence and an entry in `ui/screens/LicensesPage.kt`.
- No tracking or analytics. Never send the YouTube session to another service.
- Never change the application ID or the signing key: installed apps could no longer update.
- `sync-upstream.yml` merges Prism into `main` every day by itself. After a sync, check that Spotify, Discord or the
  Prism name did not come back.

## Finishing a change

1. Keep existing behaviour and other people's edits. Change only what the task needs.
2. Add or update a test for logic.
3. Run the checks and report the real result. If they could not run, say so; never claim a build passed.
4. Work on a branch. Commit, push, merge or release only when asked.
