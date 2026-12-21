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
| BeatClock / BeatSynchronizer / BeatTracker | Implemented | `BeatSyncTest` (19), device blend test |
| Transition planner + crossfade engine + saved transitions | Implemented | `MixBlendTest`, `DjMovesTest` |
| Beat Loop | Implemented | `LoopCoreTest`, `LoopChainTest`, device `BeatLoopAppTest` |
| Queue Rack | Implemented | `QueueRackTest` |
| Mashup Studio (2 songs, stems, beat/bar stretch, render, preview play) | Implemented | `MashupTest`, device `MashupAppTest` (28/28 bars, both videos made) |
| Video DJ (user clips/photos cut to bars, Transformer render) | Implemented | Device `MashupAppTest` video asserts |
| AI Equalizer + headphone correction | Implemented | `AiEqTest` |
| Open Mic (voice removal, Spleeter/ONNX) | Implemented | Sing tests |
| Home studio front door, Aurix icons (126 redrawn), structural rename | Implemented | Build-check green at `6dcfd3d7` (run 50750245887) |
| Settings regroup (4 groups), 17 pages | Implemented | `SettingsMapTest` |
| 14 bundled fonts (6 added Dec 2026) | Implemented | `FontSpecimenTest`, `WeightSweepTest` |

## Partially implemented

| Area | Gap |
|---|---|
| DJ personalities | Implemented as sequencer weights + blend-length scale (Smooth/Party/Retro/Desi/Chill); no per-personality transition *move* selection yet (Automix moves still chosen by `MixMoves`) |
| DJ Workspace | Two-deck console with decks/meters/scope/crossfader/transport/energy is real; waiting deck has no waveform (only the playing song is analysed for display), and true headphone cueing is impossible on one output |
| Mashup Studio | Two songs only; section/length choices exist, no per-transition timing/effects editor; export limited to what Android permits |
| Video DJ | Cuts supplied media to bars with push-in/fade/titles; no generated audio-reactive backgrounds yet |
| Home personalisation | Hero/tiles are fixed above the customizable sections (by design); sections themselves remain user-arrangeable |
| Explore freshness | Home auto-refreshes when its feed is >1h old; charts still load per visit |

## Placeholder / not implemented

- Multi-song (>2) mashups — not implemented.
- Per-deck waveform for the waiting deck — not implemented (not faked).
- Generated audio-reactive Video DJ backgrounds — not implemented.
- Podcasts — entry points removed (dormant code retained for a later update).

## Known defects / risks

- `CastNoRunAheadTest` and occasional `PlayerEditorTest`/`SolidColorBackdropTest`
  timing flakes under full-suite load; both pass on isolated rerun (workflow
  reruns failures alone).
- Daily upstream sync (`sync-upstream.yml`) merges Prism into `main` and will
  conflict with the Aurix rename/regroup — expect manual resolution; check
  Spotify/Discord/Replay do not return (CLAUDE.md rules).
- Models for Sing/beats download from Prism's GitHub releases
  (`ModelStore.BASE`) — mirror to Aurix releases pending.
- `.prismlook` naming and `PRISMLOOK1` codes still in use by Look sharing
  (rename planned with legacy decode).
- Deep-link schemes `prism://` retained for auth-return compatibility.

## Latest verified results

- Build-check run `50750245887` (commit `6dcfd3d7`): **success** — heads-up
  items since (fonts, regroup, premium pass) are verified by their own
  follow-up runs; see git history on the branch after this file.
- Mashup device run `50750245831` (commit `6dcfd3d7`): **success**.
- Completion estimate (product surface, honest): **~70%** — LISTEN is
  essentially complete, MIX is functionally complete with personalities
  landing, CREATE works for two-song mashups and media-based Video DJ;
  multi-song mashups, per-deck waveforms and generated visuals remain.
