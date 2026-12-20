---
name: aurix-harmonic-mixing
description: Use when changing key detection, Camelot rules or the order of songs in an Aurix.Studio AI DJ set or mashup (MusicKey, DjSequencer, DjFlow, MashupMatch).
---

# Harmonic mixing

## Where it lives

- `MusicKey.kt`: tonic and mode from whitened 0.74 s spectra, with how sure it is; `camelot`.
- `DjSequencer.kt`: orders a set by Camelot, octave-free tempo, the energy curve (`DjFlow`) and not one artist twice
  running. Greedy from the playing song, then 2-opt.
- `DjMoves.kt`: keys that agree → `BASS_SWAP`; clash or unknown → `FILTER_OUT`.
- `mashup/MashupMatch.kt`: speeds and keys for two songs, 0–100, with how much is known.

## Rules

- Same number, ±1 number, or the relative major/minor on the Camelot wheel blend. Anything else is a clash: choose the
  move that keeps the two apart, rather than forcing it.
- An unsure key is unknown, not a guess. Treat unknown like a clash for the move, but don't penalise it in the order.
- Suggestions stay in Hindi, Bhojpuri, Punjabi and Haryanvi (the product rule). Keys never override that.
- Order logic is pure: test it with made-up songs.

## Checks

- `DjSequencerTest`: neighbours preferred, energy curve followed, no artist twice running.
- A song whose key detection is unsure never gets `BASS_SWAP`.
