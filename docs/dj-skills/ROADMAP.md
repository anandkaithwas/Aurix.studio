# Implementation roadmap

Beat accuracy first, then the continuous stream, then anything new. Each step is one branch, with its tests, and is
merged only when asked. Nothing here is built until it is approved.

## Done during this research (a fix, not a feature)

- **Issue 3: mashup songs vanished when the page was reopened while making.** The picks now live in `MashupMaker`
  (`picks`), not in the screen. Branch `fix/mashup-keeps-songs`, with a test. Not merged.

## Phase 1: beat accuracy (no new feature, no new library)

1. Measure the speed-change delay across emulator and CI devices from `OutputTap` recordings (§2). Log only.
2. If the spread is wide: learn the delay per device in `BeatSynchronizer`, replacing the fixed `PIPE_MS`.
3. Error to the nearest bar line where bars are sure (§3).
4. Offline render checks of §2 in `TESTS.md`, as a CI step with a spectrogram sheet.
5. Blend tests at 90, 128 and 150+ BPM.

## Phase 2: the three reported issues

1. **Issue 2: the set's first song starts on its intro**, not its Peak Moment (§7). Small change in
   `startDjSegmentIfFresh`. Waiting for your answer: intro (recommended), or keep the Peak Moment.
2. **Issue 1: a continuous stream like the sets you sent.**
   - Set tempo, in bands, with a ±8 % limit (§6). A switch on the AI DJ's page, off by default at first.
   - Excerpts of 60–90 s (`DjSegmentPlanner` already makes about 75 s, between 45 and 105).
   - Exit and entry bars chosen together, avoiding two voices (§4, §5).
   - `DjSequencer` prefers the set's tempo band.

## Phase 3: closer to a mashup set

- Video DJ follows the same set (its video cuts on the same bar lines).
- A layered opener (one song's beat, another's voice), only where the mashup voice stem is already ready for both.

## Not planned

Stems separated on the phone, extra effects (backspin, scratch, gate, phaser, flanger), a new mixing engine, and
any code from Auret, dsp-synth-expert or skills_feed. See `README.md` for the reasons.
