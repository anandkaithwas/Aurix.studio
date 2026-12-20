---
name: aurix-audio-testing
description: Use when proving an Aurix.Studio audio change works - writing tests for beats, blends, loops or mashups, checking rendered sound by measurement, reading a device run's DJ log, or reviewing mix quality.
---

# Testing audio without listening

Claude can't hear, so a change is proved by numbers: synthetic tests, measured renders, and device logs. The full list
of requirements is in `docs/dj-skills/TESTS.md`.

## Level 1: pure tests

- Synthetic clicks and sines with known answers. Test at 90, 128 and 150+ BPM, and at a pair 6 % apart.
- Simulate what the phone does: pipeline delays from 150 to 1200 ms, a song that wanders 2 %, beats that are unclear.
- One behaviour per test, named for what it proves. Run the nearest classes first: `./gradlew :app:testDebugUnitTest --tests '*BeatSyncTest*'`.

## Level 2: measured renders

Render through the real processors in the JVM (as `LoopChainTest`) or from a debug build's `OutputTap` WAV files, then
measure: onset lag between the songs (under 20 ms for 90 % of the overlap), downbeats together, loudness steady within
2 dB, true peak under −1 dBTP, no jump over 0.3 of full scale, length right within 5 ms a minute. Keep a spectrogram
sheet as an artifact for a person to look at. Python for this belongs in CI scripts only, never in the app.

## Level 3: device runs

The "Build check" workflow runs `DjBlendAppTest`, `BeatLoopAppTest` and `MashupAppTest` on an emulator. Test a DJ set
on a fresh emulator, before anything heavy (making mashups left drift behind once).

## Reviewing a run (mix quality)

1. Collect every blend from the log: pair, move, tempo ratio, largest "really apart", time to come within 20 ms.
2. Flag oscillation (the error changes sign more than twice), a blend off a bar line, a trim past `MOST_TRIM`, a stretch
   past 8 %.
3. Report what was measured, what's off, and the code to look at. Never claim a blend "sounds good".

## Flaky tests

`LookTest` and `CastNoRunAheadTest` depend on timing, and some tests call live music services. Run a failure again alone
(`scripts/rerun-failed-tests.sh`) before blaming or excusing a change. Report the real result.
