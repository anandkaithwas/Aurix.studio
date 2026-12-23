# DJ Intelligence Runtime — source-backed integration

## Existing authorities retained

- MixTempo owns audio scanning and cached BPM, key and loudness.
- DjSequencer owns queue ordering and personality weights.
- DjSegmentPlanner owns excerpt and best-part selection.
- BeatClock and BeatSynchronizer own beat timing and synchronization.
- MixEngine and MixMoves own transitions and crossfade rendering.
- StemMixerProcessor and PcmDeckBuffer own live stem audio.
- PlaybackService owns playback coordination.

## Context adapter

`DjAnalysisContextFactory` maps cached MixTempo data into `DjTrackSnapshot`.
It performs no decoding, network access or blocking I/O. Unknown measurements remain unknown.

## Integration boundary

The runtime is an orchestration layer. Evaluate it off the audio render callback, convert supported recommendations into existing engine commands, and retain the standard playback fallback when measurements or engines are unavailable.

## Test coverage

The runtime integration test exercises all 83 IDs, Camelot scoring, weak-grid sync gating, candidate ranking, unavailable cue routing, invalid measurement rejection and transition-family evaluation.
