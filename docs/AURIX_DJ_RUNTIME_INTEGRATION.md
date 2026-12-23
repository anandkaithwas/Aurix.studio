# AURIX DJ Intelligence Runtime — integration boundaries

## Capability registry

The canonical registry currently contains **99 capability IDs** across 17 families. The enum, runtime registration and capability specification list are checked for one-to-one coverage by unit tests. The earlier 83-skill count was stale and has been retired.

## Existing execution authorities retained

- `MixTempo` owns audio scanning and cached BPM, key, loudness and peak measurements.
- `DjSequencer` owns queue ordering and personality weights.
- `DjSegmentPlanner` owns excerpt and best-part selection.
- `BeatClock` and `BeatSynchronizer` own beat timing and synchronization.
- `MixEngine` and `MixMoves` own transition timing, beat alignment and crossfade planning.
- `StemMixerProcessor` and `PcmDeckBuffer` own live stem audio and per-deck gain rendering.
- `PlaybackService` owns playback coordination and is the integration host.

## Live integration

`DjAnalysisContextFactory` converts cached `MixTempo` analysis into `DjTrackSnapshot`. It does not scan, decode, fetch network data or invent missing measurements.

`DjMixBrain` evaluates the outgoing/incoming pair. `PlaybackService.currentDjAssessment()` caches the decision per handover and supplies beat-sync approval to the existing `MixEngine` planning callback. In the `DjMoves` path, a rejected cross-deck sync gate withholds the incoming deck's tempo/beat grid; the existing planner can still choose an outgoing-only echo or filter fallback, but cannot create a beat-matched bass swap. DJ mode continues to use the existing crossfade engine.

## Safety and thread boundary

- Skill evaluation runs in the playback orchestration path, never in the audio render callback.
- Unknown BPM or weak beat-grid confidence does not approve beat matching.
- Unknown CPU budget or output headroom is treated as unavailable, not as spare capacity.
- Peak measurements must be present and safe before the brain marks aggressive automation as approved.
- Crossfade planning, DSP, beat-clock correction and stem output remain with their existing owners.
- If no valid assessment is available, DJ beat matching is not forced; normal transition playback remains available.

## Tests

The focused DJ intelligence suite checks 99-ID registry/runtime/spec alignment, per-capability decision coverage, Camelot wheel conversion against the canonical `MusicKey` mapping, confidence-gated sync, candidate scoring, invalid measurements, and unsupported device routes.

## Stem-backed DJ handover

The live stem route is now connected to the actual `MixEngine` handover loop:

1. The deck-preparation coordinator installs an identity-bound pair through `PlaybackServices.setLiveDjStemDecks(outgoingId, incomingId, deckA, deckB, ...)`. Deck A must be the outgoing song and deck B the exact queued incoming song. The legacy `setLiveStemDecks` API has no track identities and is deliberately not accepted for DJ handovers.
2. `MixEngine` checks that the installed pair matches the planned queue pair. A mismatch is refused rather than risking playback of the wrong audio.
3. During pre-roll, `MixEngine` cues deck B to the plan's incoming `inMs` and holds its gain at zero. The processor does not consume muted deck B, so it cannot run past the cue.
4. At handover, `MixEngine` remains the timing/beat-sync authority. The old-song tail is muted and used only as a clock; the main output remains at unity while the processor renders the two live decks.
5. Each blend update sends the actual move, progress and pivot to `StemMixerProcessor`. The existing move curve controls full-band deck gains; `BASS_SWAP` independently transfers the low-frequency component around the planned pivot.
6. The processor only ducks incoming vocals when a fresh, verified two-deck activity snapshot reports significant vocal overlap. Missing or stale evidence leaves vocal gains unchanged.
7. On completion, the incoming deck is promoted to deck A. The deck coordinator must then prepare and attach the next outgoing/incoming pair before the following stem-backed handover.

The low-frequency measurement is a 150 Hz low-pass estimate of the instrumental plane, not a separately isolated bass stem. The bass gain therefore controls the measured low band, not a true bass-stem channel. Vocal overlap ducking is bounded and conservative.

**Deck preparation:** `DjStemDeckCoordinator` now watches the active DJ queue pair, including Media3's actual next index when shuffle is enabled. It asks Sing for the two songs' vocal readers, resolves the exact audio copies already held on the phone, builds bounded PCM decks off the playback thread, aligns outgoing deck A to the current playhead, and installs the pair through `PlaybackServices.setLiveDjStemDecks`. Deck B is cued only when MixEngine has produced its actual transition plan. After MixEngine promotes deck B, the coordinator retains that deck as the next outgoing deck and prepares the following pair. Missing stems, unavailable offline audio, unsupported decoders, or an unconfigured output rate leave the ordinary DJ transition path in place; failed pairs are retried with a short backoff. Decks and temporary PCM files are released when replaced, DJ mode is switched off, or the service is destroyed.

**Remaining limits:** preparation depends on Sing being able to produce the vocal stems and on the exact song audio being available on the phone; the coordinator does not force network downloads or block the listener's playback while waiting. Live PCM decks still do not implement independent time-stretch, so the stem route remains conservative about beat sync and effects as described above. Device-level audio validation is still required.
