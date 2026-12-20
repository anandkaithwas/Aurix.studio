---
name: aurix-android-audio
description: Use when changing Aurix.Studio's audio path on Android - Media3 AudioProcessors, the sink, the player's threads, buffers, decoding, or anything that must run on cheap phones (PlaybackService, *Processor, PlayerBuffers, SpeedOutput, LiveAudio).
---

# Android audio architecture

## The path

Decoder → Aurix's chain, built in `PlaybackService` as `EdgeSilenceProcessor.Chain`, in this order: Open Mic's vocals,
`LoopProcessor` (Beat Loop), `EdgeSilenceProcessor`, `TransitionFx`, the AI EQ's ear and filters, headphone EQ, spatial,
normalizer, level, output tap, visualizer tap → Media3's Sonic (speed, pitch) → the 750 ms PCM buffer at the end of
`AudioProcessingPipeline` → `AudioTrack`. The chain reports skipped frames, so the player's position stays true. Media3
1.11.1; its source is the reference, not memory. A new processor's place in this order is a decision: say why.

## Rules for code on the audio thread (`queueInput`, `getOutput`, meters)

- No allocation, no logging, no I/O, no locks held for long, no exceptions thrown. Reuse buffers.
- Read shared values through `@Volatile` fields or atomics. Hand work to other threads, never wait for them.
- Parameters change by ramps inside the block, never in steps.

## Media3 facts that have bitten before

- `StuckPlayerDetector` fails a player whose position stands still for 10 s (30 s on an emulator) while playing. Beat
  Loop moves the position by 1 frame in 2000 for this reason.
- Skipped frames reported by the chain (`getSkippedOutputFrameCount`) change the player's position.
- Speed changes are heard about 1 s later (buffers): steer with that in mind.
- Some outputs can't stretch (`SpeedOutput.kt`).

## Cheap phones

- Buffers are sized to the heap (`PlayerBuffers.kt`): 48 MB heaps exist. Never hold whole songs as PCM in memory.
- Analysis runs one song at a time, at low priority, and stops when the screen comes on or music plays (`DjPrescan`).
- Measure before claiming speed, memory or battery figures. Don't add a native library without a size, heat and licence
  check and the owner's approval.

## Checks

Unit tests through the real processors in the JVM (as `LoopChainTest`), then a device run. A release build keeps code
shrinking off (NewPipe Extractor and Rhino need reflection).
