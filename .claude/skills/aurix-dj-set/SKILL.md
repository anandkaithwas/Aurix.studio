---
name: aurix-dj-set
description: Use when changing how an Aurix.Studio AI DJ set runs as a whole - excerpts and Peak Moment, the first song, set order, set tempo, the continuous stream (DjSegmentPlanner, DjSequencer, DjMode, PlaybackService's DJ parts, DjScreen).
---

# The AI DJ set

## How a set runs now

- `DjSegmentPlanner.kt`: a phrase-aligned excerpt per song, about 75 s (`DEFAULT_LENGTH_MS`, 45–105 s), ranked by
  sustained energy, bass and peaks, avoiding the quiet intro and the outro. Nothing is returned without a reliable grid.
- `PlaybackService.startDjSegmentIfFresh`: every song of a set, the first one too, is moved to its excerpt's start.
- `DjSequencer.kt` orders the songs; `DjMoves.kt` joins excerpt to excerpt; `Mix.kt` settles each song back to its
  own speed after the blend.
- `DjScreen.kt`: the AI DJ's own page is where a set starts. One tap on Start must always lead to music, also on a new
  install (`firstSet`). There is no DJ button in the player, its menu or the queue.
- Keys and tempos read over Wi-Fi only, or also mobile data: one choice, on the AI DJ's page (`dj_on_cellular`).

## Reference: what real sets do (the three videos studied, December 2026)

One tempo held for long stretches (about 128, or 86–99), songs changed every 60–90 s, loud throughout, and re-edited
Bollywood songs. See `docs/dj-skills/ALGORITHMS.md` §6 (set tempo) and §7 (the first song).

## Rules

- Product rules first: Hindi, Bhojpuri, Punjabi and Haryanvi suggestions only; no Spotify or Discord; feature names as
  in `CLAUDE.md` (AI DJ, Peak Moment, Flow Shuffle).
- A set tempo never stretches a song past 8 %. A song outside the band changes the tempo with a clean move, not a stretch.
- Keep pitch at 1 in set tempo.
- A new switch goes on the AI DJ's page, with its text in every `values-*/strings.xml`.
- Excerpt and order logic stays pure and tested.

## Checks

`DjSegmentPlannerTest`, `DjSequencerTest`, `DjMovesTest`, then `DjBlendAppTest` on a device. For set tempo: no
speed past ±8 % over a 5-song set.
