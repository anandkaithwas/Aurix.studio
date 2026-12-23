# AURIX Professional DJ Intelligence — Canonical Capability Registry v1

Branch: `feature/aurix-professional-dj-intelligence`

## Counting and taxonomy decision

The recovered 16-family taxonomy contains **96 named capabilities** (A–P). This version preserves all 96 original IDs and adds three explicitly marked cross-cutting platform capabilities, for **99 total**, rather than silently renumbering or merging the original taxonomy:

- OR-01 — Capability orchestration
- OR-02 — Resource and realtime budget governance
- OR-03 — Graceful degradation and fallback

These three additions are cross-cutting architecture capabilities, distinct from the 96 domain capabilities.

## Capability families

| Prefix | Family | Count |
|---|---|---:|
| MI | Music Intelligence | 8 |
| MS | Musical Structure Intelligence | 8 |
| BS | Beatmatching and Synchronization | 8 |
| HM | Harmonic Mixing | 5 |
| PT | Phrase and Transition Timing | 5 |
| EQ | Professional EQ Mixing | 6 |
| TR | Transition Design | 8 |
| ST | Stem Intelligence | 8 |
| CR | Creative DJ Performance | 5 |
| FX | Effects Intelligence | 5 |
| AQ | Audio Quality and Mastering | 5 |
| SP | DJ Set Planning | 5 |
| LP | Live Performance | 5 |
| IA | Intelligent Adaptation | 5 |
| VD | Video DJ Intelligence | 5 |
| QA | Quality Assurance | 5 |
| OR | Platform Orchestration (cross-cutting additions) | 3 |
| **Total** | | **99** |

## Canonical capability list and repository mapping

The authoritative names, purposes, current status and source evidence are in:
`app/src/main/java/com/aurix/studio/playback/djintelligence/DjCapabilityContracts.kt`,
object `DjCapabilityRegistry.all`.

Statuses mean:
- `REUSES_EXISTING_IMPLEMENTATION`: existing code is the intended engine; integrate through an adapter, do not duplicate.
- `PARTIALLY_IMPLEMENTED`: source exists but the capability needs additional analysis, wiring or validation.
- `IMPLEMENTATION_REQUIRED`: no end-to-end implementation has been verified.
- `MODEL_OR_DEVICE_DEPENDENCY`: execution depends on an available model or hardware/output route.
- `CONTRACT_DEFINED`: this registry/policy foundation exists; the feature implementation remains outstanding.

## Architecture contracts

- `DjCapability<I, O>`: typed asynchronous capability boundary.
- Sixteen family ports plus orchestration port: typed integration seams.
- `CapabilitySpec`: stable ID, purpose, status, repository evidence and dependencies.
- `DjCapabilityPolicy`: pure decision boundary.
- `DefaultDjCapabilityPolicy`: rejects invalid confidence, unprepared realtime work, unavailable model/device dependencies and unimplemented capabilities.
- Audio callback rule: no suspend calls, I/O, model inference, allocation-heavy work or blocking locks from the render callback. Precompute bounded data and publish immutable snapshots to the audio chain.

## Existing engines explicitly preserved

- Beat timing/synchronization: `BeatTracker.kt`, `BeatClock.kt`, `BeatSynchronizer.kt`.
- Track ordering/personality: `DjSequencer.kt`, `DjMode.kt`.
- Segment choice: `DjSegmentPlanner.kt`.
- Transition and crossfade: `Transitions.kt`, `Mix.kt`, `MixMoves.kt`, `TransitionFx.kt`.
- Stem PCM path: `playback/stem/`.
- Mashup/stem separation: `playback/mashup/`, `playback/sing/`.
- Video DJ: existing Video DJ maker, `VideoSync.kt`, Media3 Transformer.
- Existing playback and service path remains authoritative.

## Tests added

`DjCapabilityRegistryTest` verifies:
1. Exactly 99 unique capability IDs.
2. All 16 original families plus the 17th cross-cutting family are present.
3. Beat sync and transition capabilities map to the existing engines.
4. Unprepared realtime requests are rejected.
5. Invalid confidence is rejected.
6. Unimplemented capabilities are not falsely marked executable.

## Important status

This commit establishes the canonical registry, typed contracts and first policy tests. It does **not** claim that all 99 runtime capabilities are complete. Each capability remains independently status-tracked until its adapter/implementation and end-to-end test are merged.
