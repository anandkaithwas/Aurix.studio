# AURIX DJ Intelligence Runtime — integration boundaries

## Capability registry

The canonical registry currently contains **99 capability IDs** across 17 families. The enum, runtime registration and capability specification list are checked for one-to-one coverage by unit tests. The earlier 83-skill count was stale and has been retired.

## Existing execution authorities retained

- `MixTempo` owns audio scanning and cached BPM, key, loudness and peak measurements.
- `DjSequencer` owns queue ordering and personality weights.
- `DjSegmentPlanner` owns excerpt and best-part selection.
- `BeatClock` and `BeatSynchronizer` own beat timing and synchronization.
- `MixEngine` and `MixMoves` own transitions and crossfade rendering.
- `StemMixerProcessor` and `PcmDeckBuffer` own live stem audio.
- `PlaybackService` owns playback coordination and is the integration host.

## Live integration

`DjAnalysisContextFactory` converts cached `MixTempo` analysis into `DjTrackSnapshot`. It does not scan, decode, fetch network data or invent missing measurements.

`DjMixBrain` evaluates the outgoing/incoming pair. `PlaybackService.currentDjAssessment()` caches the decision per handover and supplies beat-sync approval to the existing `MixEngine` planning callback. In the `DjMoves` path, a rejected cross-deck sync gate withholds the incoming deck's tempo/beat grid; the existing planner can still choose an outgoing-only echo or filter fallback, but cannot create a beat-matched bass swap. DJ mode continues to use the existing crossfade engine.

## Safety and thread boundary

- Skill evaluation runs in the playback orchestration path, never in the audio render callback.
- Unknown BPM or weak beat-grid confidence does not approve beat matching.
- Unknown CPU budget or output headroom is treated as unavailable, not as spare capacity.
- Peak measurements must be present and safe before the brain marks aggressive automation as approved.
- Crossfade execution, DSP, beat-clock correction and stem output remain with their existing owners.
- If no valid assessment is available, DJ beat matching is not forced; normal transition playback remains available.

## Tests

The focused DJ intelligence suite checks 99-ID registry/runtime/spec alignment, per-capability decision coverage, Camelot wheel conversion against the canonical `MusicKey` mapping, confidence-gated sync, candidate scoring, invalid measurements, and unsupported device routes.
