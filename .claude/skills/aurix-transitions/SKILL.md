---
name: aurix-transitions
description: Use when changing crossfades, AI DJ moves, EQ, filters or transition effects in Aurix.Studio (Mix, DjMoves, MixMoves, TransitionFx, Transitions, AiEq, ParametricEq).
---

# Transitions, EQ and effects

The transition planner and the crossfade engine are kept. Add to them; don't replace them.

## Where it lives

- `Mix.kt`: equal-power crossfade, the tail player, auto length (`AUTO_MAX_MS` 12 s), settling back to the song's own
  speed after a blend (`SETTLE_MS` 4 s).
- `DjMoves.kt` (AI DJ, excerpt to excerpt): `BASS_SWAP` on a bar line, `FILTER_OUT`, `ECHO_OUT`, a short sweep where
  there's no beat. `LONGEST_MS` 10.5 s, `NO_BEAT_MS` 4.5 s, `MOST_FADE_MS` 12 s.
- `MixMoves.kt` (Automix, whole songs): phrases of 16 beats, outro and intro rules.
- `TransitionFx.kt`: per-song ramps of each parameter in the song's own time, plus the echo's length.
- `AiEq.kt`, `ParametricEq*.kt`: the AI Equalizer, which shows what its filters really do.

## Rules

- Beats together come first: no new effect until the blend it rides on measures in time (`aurix-beat-sync`).
- A move starts and ends on a bar line, by the song's own `BeatClock`.
- Two voices at once is the most audible fault. Prefer the move and the bars where only one song sings
  (`docs/dj-skills/ALGORITHMS.md` §4–§5).
- Loudness holds across the hand-over (equal power). The sum stays under −1 dBTP.
- Filter and EQ changes ramp; never step a filter's frequency in one block (zipper noise).
- The console shows real readings or nothing: never animate made-up meters.
- Don't add FireTheDJ-style effect recipes (backspin, scratch, gate, phaser, flanger) without a decision from the owner.

## Checks

`DjMovesTest`, `SkipFade*Test`, an offline render of the blend (loudness, true peak, clicks), then a device run.
