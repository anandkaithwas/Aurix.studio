---
name: aurix-beat-sync
description: Use when changing how Aurix.Studio keeps two songs' beats together during an AI DJ blend or crossfade (BeatSynchronizer, ShiftProcessor, Mix's tail player), or when blends drift apart.
---

# Beat sync

Beat accuracy comes before any new effect.

## How it works now

- `Mix.kt`: a second player (`buildTail`) carries the ending song; the main player starts the next one, silent, then
  fades in. `ShiftProcessor` moves the tail by whole frames to put it in step while it is still muted.
- `BeatSynchronizer.kt`, from each song's own `BeatClock`:
  - `match`: the speed that covers the follower's beats in the leader's time (octave-free `perBeat`), capped at
    `MOST_STRETCH` 0.12;
  - plus a trim in proportion to the gap: at most `MOST_TRIM` 0.03, changing by at most `MOST_STEP` 0.012 per tick;
    `EARLY_TRIM` 0.08 while the song is only just coming in;
  - corrections still in the pipeline are counted over `PIPE_MS` (1 s), so it doesn't ask twice;
  - `jumpTo` while the incoming song is still silent and the gap is over `JUMP_MS` (130);
  - where either song's beats aren't trusted, it stops steering and holds the last good speed.
- `errorMs` rounds to the nearest beat (the shortest way round).

## Rules

- Keep the controller's shape. Change one constant at a time, with a test that fails before and passes after.
- Never steer on beats that aren't trusted. Never stretch past the caps. Never steer while Beat Loop is busy (`mayBlend`).
- Speed changes are heard late: account for it (`PIPE_MS`), don't fight it with bigger corrections.
- Read positions as heard (`PlayerConnection.position`, `loopHeardMs`), not the player's raw position.

## Known gaps (see `docs/dj-skills/ALGORITHMS.md`)

- §2: the delay is a fixed 1 s; phones differ. Measure it first from `OutputTap` recordings.
- §3: with sure bars, measure to the nearest bar line, or a one-beat slip is held as "in time".

## Steps

1. Reproduce with `BeatSyncTest`'s simulated pipeline (delays 150–1200 ms), and in the log ("really apart").
2. Change, then the whole `BeatSyncTest`, `DjMovesTest`, and blends at 90/128/150+ BPM.
3. A device run of `DjBlendAppTest` on a fresh emulator; follow the review steps in `aurix-audio-testing`.
