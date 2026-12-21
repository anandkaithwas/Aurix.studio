# Aurix.Studio — Technical Roadmap

## Architecture

```
AURIX EXPERIENCE LAYER
├── Listen   ui/screens (Home, Library, Search, player, lock screen, widgets, TV, Auto)
├── Mix      ui/screens/DjScreen.kt + DjConsole.kt (two-deck workspace)
│            playback/DjMode.kt, DjSequencer.kt, DjMoves.kt, BeatSynchronizer.kt
└── Create   ui/screens/MashupScreen.kt, VideoDjScreen.kt
             playback/mashup/ (Maker, Plan, Render, Stretch, Picks, Match, VideoDjMaker)

AURIX INTELLIGENCE (shared)
├── BeatTracker / BeatClock / BeatFinder — where the beats and bars are
├── MusicKey + KeyDetector — musical key
├── MixTempo / Tempo — tempo and song shape (SongWaves)
├── Energy loudness ranking in DjSequencer.energies
└── Transition planner (Transitions.kt) + crossfade engine (Mix.kt, MixMoves.kt,
    TransitionFx) — how songs are handed over

FOUNDATION (inherited, preserved)
└── Media3/ExoPlayer playback (PlaybackService, PlayerConnection), Room DB,
    YouTube Music client (data/innertube), lyrics providers, downloads,
    casting (connect/), Android Auto (MediaTree/CarLyrics), backup, updater
```

Wiring is manual in `AppContainer.kt` (no DI framework). Analysis results
(tempo/key/shape) are cached by `MixTempo`/`SongWaves` and shared between the
AI DJ, mashup studio and Video DJ; the mashup path additionally separates
vocals (`playback/sing/`, Spleeter via ONNX Runtime) and reads bars with the
Beat This! model (`BeatFinder`), falling back to the app's own tracker.

## Phases

### P0 — Engineering foundation (verified, ongoing)
- BeatClock/BeatSynchronizer/BeatTracker: implemented, unit-tested
  (`BeatSyncTest`, `BeatTrackerTest`); device-verified in `DjBlendAppTest`
  (beats typically 5–54 ms apart closing to ≤20 ms).
- Transition planner + crossfade engine (`Transitions`, `MixEngine`,
  `MixMoves`, `TransitionFx`): implemented and tested (`MixBlendTest`,
  `DjMovesTest`). Personalities and blend-length scaling layer on top of
  `MixEngine.autoLengthMs` rather than replacing it.
- Rule: any sync/planner change must keep the device blend test green.

### P1 — Product identity (largely done)
- Studio home (hero, feature tiles, Recently Played), Aurix icon set,
  structural Prism→Aurix rename, dark premium default, regrouped settings
  (4 groups), skeleton loading rows, flagship haptics.
- Remaining: photographic/generated hero artwork; TV and Android Auto
  screenshot refresh (no Aurix captures yet).

### P2 — DJ experience (in progress)
- AI DJ screen + two-deck console (decks, live meters, scope, crossfader,
  energy pads, transport) — implemented in `DjConsole.kt`.
- **DJ personalities** (Smooth/Party/Retro/Desi/Chill): sequencer weights,
  tempo tolerance and blend-length scale (see `DjPersonality` in
  `DjSequencer.kt`), stored in settings, picked on the AI DJ page.
- Pending: per-deck waveforms for the waiting deck (needs analysis plumbing
  for the next song; not faked), cue/preview listening (single-output phones
  cannot do true headphone cueing).

### P3 — Music creation (implemented, improving)
- Mashup Studio: two-song flow with compatibility recommendations
  (`MashupPicks`/`MashupMatch`), user always chooses song two, beat/bar
  aligned render (`MashupPlan`/`MashupRender`/`Stretch`), preview by playing
  the rendered file, export to Music folder where the OS permits.
- Sequential medley structure for non-layered pairs; bar-length overlaps.
- Pending: multi-song (>2) mashups; finer user timing/effect adjustments
  beyond length choice.

### P4 — Visual experience (implemented, optimising)
- Video DJ: listener's clips/photos cut to mashup bars with push-in effects,
  titles and the mashup as soundtrack, rendered by Media3 Transformer.
  Requires user media (album-cover fallback removed).
- Pending: audio-reactive background generation (visualizer-driven scenes);
  battery profiling on low-end devices.

### P5 — Production readiness (continuous)
- Regression: build-check workflow (unit tests, failed-test rerun) +
  mashup device workflow (emulator: loop/blend/mashup/video end-to-end).
- Accessibility: reduced motion honoured; large-text layouts tested.
- Known flakes: `CastNoRunAheadTest`, `PlayerEditorTest` timing under load;
  rerun-passes are recorded as flakes, not hidden.

## Key decisions

- **No new dependencies** for analysis: reuse BeatTracker/BeatClock,
  SongWaves shapes and MixTempo caches across DJ/mashup/Video DJ.
- **Offline-first analysis:** keys/tempos/vocals read on-device (ONNX);
  network only for downloads the user asks for (mobile-data gate for DJ reads).
- **Voice separation honesty:** Spleeter stems; QUICK (band-split) fallback is
  labelled as rough in the UI data (`Mashup.rough`).
- **Persistence names stay** where renaming would break upgrades
  (`PrismDatabase`, preference keys, deep-link schemes, log tags).
