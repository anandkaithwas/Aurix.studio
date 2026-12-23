# AURIX Transition Studio

Status: design baseline for the native AURIX crossfade experience.

## Product goal

Replace the inherited four-card crossfade picker with an AURIX-owned transition experience. The experience must explain and expose three independent decisions:

1. **Timing** — when the outgoing track yields to the incoming track.
2. **Blend** — how the two tracks' levels move during the overlap.
3. **Treatment** — what musical processing happens during the overlap.

Do not copy Prism's card layout, labels, explanatory copy, or curve illustrations. Keep required upstream licence and copyright notices intact.

## Proposed settings experience

### Playback > Track transitions

A compact master control:
- **Track transitions**: Off / On.
- Subtitle reports the active profile, e.g. `AURIX Flow · Adaptive`.

When enabled, open a dedicated full-height or tall-sheet **Transition Studio** rather than a four-card preset picker.

### 1. Transition profile

Four AURIX profiles, with distinct responsibilities:

- **Natural** — adaptive overlap based on detected outro/intro boundaries and silence. No forced tempo change.
- **Beatmatch** — aligns compatible tracks on beat/downbeat and applies bounded tempo correction.
- **AURIX Flow** — intelligent profile; evaluates tempo, beat confidence, energy, intro/outro structure and available stem analysis, then chooses a suitable transition treatment. Falls back gracefully when analysis is unavailable.
- **Manual** — user-defined overlap duration and blend curve.

AURIX Flow is the signature profile and the recommended default for AI DJ. Do not promise stem-aware transitions until the live stem path is actually connected to audio output.

### 2. Blend character

Use a clear, original set of blend laws, independent of the profile:
- **Balanced** — perceptually even handover; avoids an audible loudness dip.
- **Soft** — gradual, restrained movement for ambient/acoustic material.
- **Punch** — decisive handover with a shorter centre exchange.
- **Linear** — predictable level ramp for manual control.

The audio engine owns the gain-envelope implementation. UI previews must call the same pure gain functions as playback; never maintain a second, illustrative-only set of curves.

### 3. Timing

- Adaptive: chosen per pair from detected musical boundaries.
- Manual: 1–30 seconds.
- Respect available audio, short tracks, silence, seek position, buffering and album continuity.
- Show the actual planned overlap duration when a transition is queued.

### 4. Musical alignment

- Beat alignment toggle for profiles where it is supported.
- Display detected BPM and confidence when available.
- Tempo correction must be bounded and reversible; never drift the main player indefinitely.
- Downbeat alignment is preferred over matching arbitrary beat positions.

### 5. Transition treatments

AURIX Flow may choose from:
- Clean blend
- Bass exchange
- Filter sweep
- Echo release
- Stem handover (only when the stem deck pipeline is available and healthy)

Each treatment must be capability-gated and have a safe clean-blend fallback.

## Playback invariants

- No clipping or uncontrolled summed gain.
- No clicks at transition start, end, cancellation or parameter changes.
- Pause, seek, repeat, skip, buffering, playback errors, casting and audio-focus changes must not strand either deck at partial volume.
- The outgoing track must never fade into silence while the incoming track is not actually playing.
- The normal player and AI DJ deck path must use the same transition intent and gain-envelope definitions.
- Existing saved transitions, Mashup, Sing, beat-sync and stem playback must remain functional.
- Existing preferences must be migrated or mapped without silently changing listener choices.

## Implementation sequence

1. **Implemented:** Add the pure AURIX gain-envelope processor, compatibility mapping and deterministic unit tests.
2. **Implemented:** Route ordinary two-player crossfades through the native envelope without changing deck lifecycle behaviour.
3. **Implemented, pending CI/device validation:** Route the AI DJ's duplicate-source deck-to-main handover through the shared linear envelope. Linear amplitude exchange is intentional here because both outputs are the same incoming recording; equal-power would create a correlated-signal level bump.
4. **Next:** Replace the inherited preset sheet with Transition Studio and shared curve previews.
5. Add adaptive analysis and treatment selection incrementally, with feature-gated fallbacks.
6. Validate on-device: headphones and speaker output, short/long tracks, low-end Android, buffering, seek/skip and repeated transitions.

## Acceptance criteria

- The selected profile, blend character and timing have explicit, independently testable semantics.
- Preview and playback produce the same gain values for the same transition progress.
- Automated tests cover endpoints, monotonicity, continuity, finite values, gain ceiling and interruption recovery.
- Existing preferences and user-created transitions survive upgrade.
- No claim of AI/stem-aware mixing is shown unless the relevant analysis and PCM output path are active.
