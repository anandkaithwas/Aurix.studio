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
| AI DJ by hand (desk, effect and length, Mix now, pads, cues, jumps, loops, sets by length, mix recording) | Implemented | `DjByHandTest`, `DjDeskTest`, device `DjByHandAppTest` |
| Lines of music (phrase detection), smart gain | Implemented | `DjByHandTest` |
| Mix reports (history, dashboard, scores, BPM, energy, keys, written report) | Implemented | `DjLogTest`, `DjStudioTest`, device `DjByHandAppTest` |
| DJ setup (panels, layouts, 8 console themes, visualizers, gestures, keyboard, quick controls) | Implemented | `DjLogTest`, `DjStudioTest`; gestures and keyboard not yet tried on a real phone |
| Stem Studio (voice and instrumental as files) | Implemented | `DjStudioTest`, device `MashupAppTest.aSongIsSplitIntoItsVoiceAndItsMusic` |
| Mashup by hand (levels, key, speed, taking turns) | Implemented | `DjLogTest`, `MashupScreenTest`; the finished sound with options hasn't a device test |
| AI DJ widget | Implemented | `WidgetRenderTest`, device `DjByHandAppTest` (loop); not yet tried on a real launcher |
| Music or video, own video player for every format, all of YouTube on the video side | Implemented | "Videos and AI DJ on a device" (videos job) |
| AI Equalizer + headphone correction | Implemented | `AiEqTest` |
| Open Mic (voice removal, Spleeter/ONNX) | Implemented | Sing tests |
| Home studio front door, Aurix icons (126 redrawn), structural rename | Implemented | Build-check green at `6dcfd3d7` (run 50750245887) |
| Settings regroup (4 groups), 17 pages | Implemented | `SettingsMapTest` |
| 14 bundled fonts (6 added Dec 2026) | Implemented | `FontSpecimenTest`, `WeightSweepTest` |

## Partially implemented

| Area | Gap |
|---|---|
| DJ Workspace | Two-deck console with decks/meters/scope/crossfader/transport/energy and both songs' waveforms are real; true headphone cueing is impossible on one output |
| Mashup Studio | Section/length choices exist, no per-transition timing/effects editor; export limited to what Android permits |
| Home personalisation | Languages, first songs and studio keys are fixed above the customizable sections (by design); sections themselves remain user-arrangeable |
| Explore freshness | Home is made anew each time the app is opened; charts still load per visit |

## Placeholder / not implemented

- Podcasts — entry points removed (dormant code retained for a later update).

## Known defects / risks

- Blends can begin 150–300 ms off the beat on the emulator and settle in about two seconds; how far off differs from run to run
  with the same code (the next player is slow to start there). `DjBlendAppTest` fails now and then for it. Whether it's heard on
  the owner's phone isn't known yet.
- Maven Central turns GitHub's machines away at times (HTTP 429): then over 2000 tests fail at once with "Failed to fetch maven
  artifact". Nothing is wrong with the code; run it again.
- `CastNoRunAheadTest` and occasional `PlayerEditorTest`/`SolidColorBackdropTest`
  timing flakes under full-suite load; both pass on isolated rerun (workflow
  reruns failures alone).
- `.prismlook` naming and `PRISMLOOK1` codes still in use by Look sharing
  (rename planned with legacy decode).
- Deep-link schemes `prism://` retained for auth-return compatibility.

## Latest verified results

- 2 January 2027, `11a47a2` (`fix/mix-studio`): signed build `53233775904` **success** with the whole unit suite; device run
  `53233777598`: AI DJ (4 tests) and videos **success** (its third job plays `main` as it was, for comparison, and failed on the blends' timing);
  mashups and Stem Studio `53223273397` (`a6e9feb`) **success**.
- Mashup device run `51166605572` (commit `4e4fd85b`, `fix/mashup-live-decks`): **success** — a hand-over on the live
  decks (no late frames, the player 27 ms off as it took over), mashups of two and three songs, 28 of 28 bars in place.

- Build-check run `50750245887` (commit `6dcfd3d7`): **success** — heads-up
  items since (fonts, regroup, premium pass) are verified by their own
  follow-up runs; see git history on the branch after this file.
- Mashup device run `50750245831` (commit `6dcfd3d7`): **success**.
- Completion estimate (product surface, honest): **~70%** — LISTEN is
  essentially complete, MIX is functionally complete with personalities
  landing, CREATE works for mashups of two to ten songs.
