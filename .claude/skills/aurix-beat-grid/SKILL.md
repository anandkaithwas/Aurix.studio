---
name: aurix-beat-grid
description: Use when changing how Aurix.Studio finds a song's tempo, beats, downbeats, bars or phrases (MixTempo, BeatTracker, BeatClock, mashup BarGrid and BeatFinder).
---

# Beat grid

Every blend, loop and mashup stands on the grid. A wrong grid can't be fixed by better syncing.

## Where it lives (`app/src/main/java/com/aurix/studio/playback/`)

- `MixTempo.kt`: one tempo with its `confidence` (z-score; below `MIN_CONFIDENCE` 3.0, Mix blends without lining
  beats up), `firstSoundMs`, fades and intros. Tempos above `HALVE_ABOVE_BPM` (152) are halved.
- `BeatTracker.kt`: every beat as heard. Pass 1: tempo every second (`STEP_S`) from onsets over 10 s (`LOOK_S`).
  Pass 2: beats on onsets about a beat apart; a beat nobody plays is carried over.
- `BeatClock.kt`: `beatAt(ms)`, `msAt(beat)`, `periodAt`, `trustAt`; `BeatMap` (beats as heard, `barOffset`,
  `barsSure`) or one steady `Tempo` when there is no map. `TRUSTED` = 0.35.
- `mashup/BeatFinder.kt` (Beat This!, MIT) and `mashup/BarGrid.kt`: bars for mashups, `beatsPerBar` 3, 4 or 6.

## Rules

- Tempo is compared octave-free (×1, ×2, ×½). Never "fix" an octave by guessing a genre.
- A song can wander: keep beats as heard. Don't replace `BeatMap` with one tempo for the whole song.
- Say how sure: `trust`, `barsSure`, `confidence`. Code that uses the grid must check them and fall back
  (no sync, a short sweep) where they are low. Never invent beats where none are heard.
- A grid adjusted at play time is for that play only. Changing what is stored needs `BeatClock.VERSION` raised.
- Analysis runs off the main thread, on PCM decoded at a limited rate, and stops when the phone is busy
  (`DjPrescan` rules).

## Steps for a change

1. Read the class header and its test (`BeatSyncTest`, mashup tests) before editing.
2. Add a synthetic case: clicks at 90, 100, 128, 150 BPM; a 2 % wander; downbeat on beat 2; a beatless intro.
3. Check every beat within 10 ms, bars right, and `trust` low where it should be.
4. Then a device run (`aurix-audio-testing`).

Ideas and their sources: `docs/dj-skills/ALGORITHMS.md` §1, §4.
