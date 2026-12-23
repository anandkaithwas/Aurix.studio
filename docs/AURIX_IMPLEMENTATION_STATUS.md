# Aurix.Studio — Implementation Status

Verified against source on `fix/reference-features` @ `6dcfd3d7`+ (then merged
to `main`). Test evidence: GitHub Actions build-check and mashup device runs
cited per item. "Implemented" means code path runs end-to-end, not merely a
screen exists.

## Implemented (verified)

| Area | Status | Evidence |
|---|---|---|
| Playback, queue, media session, notifications, Android Auto | Implemented | Build-check unit suite; device `DjBlendAppTest`, `BeatLoopAppTest` |
| YouTube Music/search/library, signed-in sync | Implemented | `data/innertube`, unit tests |
| Lyrics (word-by-word, sync yourself, LRCLIB share, translations) | Implemented | Lyrics tests in build-check |
| Offline downloads + smart downloads | Implemented | Download tests |
| Casting (Cast/Handoff/Together), TV app | Implemented | Cast tests; `CastNoRunAheadTest` is a known timing flake (passes alone) |
| AI DJ (scan, order, blend on bar lines) | Implemented | `DjBlendAppTest` on emulator: beats 5–54 ms apart, closing ≤20 ms |
| DJ personalities (Smooth/Party/Retro/Desi/Chill) | Implemented | Sequencer weights + tempo tolerance + blend-length scale in `DjPersonality`; `DjSequencerTest.personalitiesSteerTheChoices` |
| BeatClock / BeatSynchronizer / BeatTracker | Implemented | `BeatSyncTest` (19), device blend test |
| Transition planner + crossfade engine + saved transitions | Implemented | `MixBlendTest`, `DjMovesTest` |
| Beat Loop | Implemented | `LoopCoreTest`, `LoopChainTest`, device `BeatLoopAppTest` |
| Queue Rack | Implemented | `QueueRackTest` |
| AI DJ live decks (next two songs in 4 layers, mood recipes, effects) | Implemented | `LiveDecksTest`, `PcmDeckBufferTest`, device `DjBlendAppTest.theDecksMixSongsInLayers` |
| Mashup Studio (2 to 10 songs, stems, beat/bar stretch, render, preview play) | Implemented | `MashupTest`, device `MashupAppTest` (two and three songs) |
| AI Equalizer + headphone correction | Implemented | `AiEqTest` |
| Open Mic (voice removal, Spleeter/ONNX) | Implemented | Sing tests |
| Home studio front door, Aurix icons (126 redrawn), structural rename | Implemented | Build-check green at `6dcfd3d7` (run 50750245887) |
| Settings regroup (4 groups), 17 pages | Implemented | `SettingsMapTest` |
| 14 bundled fonts (6 added Dec 2026) | Implemented | `FontSpecimenTest`, `WeightSweepTest` |

## Partially implemented

| Area | Gap |
|---|---|
| DJ Workspace | Two-deck console with decks/meters/scope/crossfader/transport/energy is real; waiting deck has no waveform (only the playing song is analysed for display), and true headphone cueing is impossible on one output |
| Mashup Studio | Section/length choices exist, no per-transition timing/effects editor; export limited to what Android permits |
| Home personalisation | Hero/tiles are fixed above the customizable sections (by design); sections themselves remain user-arrangeable |
| Explore freshness | Home is made anew each time the app is opened; charts still load per visit |

## Placeholder / not implemented

- Per-deck waveform for the waiting deck — not implemented (not faked).
- Podcasts — entry points removed (dormant code retained for a later update).

## Known defects / risks

- `CastNoRunAheadTest` and occasional `PlayerEditorTest`/`SolidColorBackdropTest`
  timing flakes under full-suite load; both pass on isolated rerun (workflow
  reruns failures alone). CI/build-check already reruns only failed tests
  (`scripts/rerun-failed-tests.sh`).
- Upstream sync (`sync-upstream.yml`) is now PR-based (no direct merge/push to
  `main`); merge conflicts still require manual resolution. After merging,
  confirm Spotify/Discord/Replay do not return (CLAUDE.md rules).
- Models for Sing/beats now download from Aurix's own GitHub release
  (`ModelStore.BASE` -> `anandkaithwas/Aurix.studio` models-v1 mirror).
- Look sharing now uses the `.aurixlook` extension in code/UI; legacy
  `.prismlook` files and `PRISMLOOK1:` codes are still accepted for
  compatibility.
- Deep-link schemes `prism://` retained for auth-return compatibility.

## Progress log (2026-12-23)

- Rectified on branch `fix/rectify-known-issues` (from `main@023ebc7e`):
  - cherry-picked release/CI hardening: `d6f8cfe8`, `2e19ce78`, `501a2003`,
    `a5312d9b` (production keystore guard, split verify/publish release
    workflow, build-check on main/PRs, PR-based upstream sync).
  - mirrored Sing/ONNX model assets to
    `https://github.com/anandkaithwas/Aurix.studio/releases/tag/models-v1`
    and pointed `ModelStore.BASE` to the Aurix release.
  - updated Look file naming/docs to `.aurixlook` while keeping legacy
    `.prismlook` / `PRISMLOOK1:` import compatibility.
- Not merged/cherry-picked automatically:
  - `eff43109` (`origin/fix/mashup-dj-console-contract`) conflicts with the
    current `LiveDeckProcessor`/`DjDecks` architecture on `main`.
- Verification: not run here (no Java/Android SDK in this environment).

## Latest verified results

- Mashup device run `51166605572` (commit `4e4fd85b`, `fix/mashup-live-decks`): **success** — a hand-over on the live
  decks (no late frames, the player 27 ms off as it took over), mashups of two and three songs, 28 of 28 bars in place.

- Build-check run `50750245887` (commit `6dcfd3d7`): **success** — heads-up
  items since (fonts, regroup, premium pass) are verified by their own
  follow-up runs; see git history on the branch after this file.
- Mashup device run `50750245831` (commit `6dcfd3d7`): **success**.
- Completion estimate (product surface, honest): **~70%** — LISTEN is
  essentially complete, MIX is functionally complete with personalities
  landing, CREATE works for mashups of two to ten songs;
  per-deck waveforms remain.
