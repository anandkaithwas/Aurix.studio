---
name: aurix-time-stretch
description: Use when changing speed, pitch or key in Aurix.Studio's playback or mashups (Media3 Sonic, SpeedOutput, keepingLoop, mashup Stretch WSOLA), or when a stretched song sounds wrong or stops.
---

# Time stretching

## Two stretchers, two jobs

- **Live playback**: Media3's Sonic inside `DefaultAudioSink` (speed with pitch kept). Used by blends and the Speed
  button. Steered every tick by `BeatSynchronizer`.
- **Mashups, rendered ahead**: `mashup/Stretch.kt`, WSOLA. `sourceAt` maps mashup seconds to song seconds bar by bar
  (`BarGrid`), so bars land exactly even when the singer drifts. The voice stem is cut at the very same places as the
  mix, so taking it out stays exact. `MashupPlan.MOST_STRETCH` 0.10.

## Rules

- Limits: 8 % for a blend (`DjMoves.MAX_STRETCH`), 6 % for Automix (`MixMoves.MAX_STRETCH`), 12 % for the
  synchronizer's cap, 10 % in mashups. Past about 8 % voices start to sound wrong; stay inside.
- Keep pitch at 1 when only the tempo should change. A key move is a separate, small pitch change (`MashupMatch`).
- `SpeedOutput.kt`: some outputs can't stretch (offloaded, tunneled, float PCM past the processors). Check it before
  asking for a speed; never fight the sink when it puts the speed back.
- While Beat Loop holds, a speed or pitch change goes through `keepingLoop`.
- Never add a desktop stretcher (Rubber Band, SoundTouch native builds) without a licence check, a size check and approval.

## Checks

- A sine and a click track stretched by ±2, ±5, ±8 %: length right within 5 ms per minute, pitch unchanged, no clicks.
- For WSOLA: the voice stem and the mix stay sample-aligned after stretching.
