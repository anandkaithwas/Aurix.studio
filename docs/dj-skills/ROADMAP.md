# Implementation roadmap

Beat accuracy first, then the continuous stream, then anything new. Each step is one branch, with its tests, and is
merged only when asked. Nothing here is built until it is approved.

## Done during this research (a fix, not a feature)

- **Issue 3: mashup songs vanished when the page was reopened while making.** The picks now live in `MashupMaker`
  (`picks`), not in the screen. Branch `fix/mashup-keeps-songs`, with a test. Not merged.

## Phase 1: beat accuracy (no new feature, no new library)

Done on `fix/dj-phase1` (21 December 2026):

- The delay is learned per phone (§2): each blend fits it from its own readings (`BeatSynchronizer.heardAfterMs`), and
  `SpeedLag` keeps the middle of the last five, plus 100 ms, from the second blend on. Measuring a spread across phones
  first was dropped: the app sends nothing anywhere, so only the phone itself can know its own figure.
- With sure bars, a song still all but silent is put on the other's bar line (§3).
- Blend tests at 90, 128, 150 and 172 BPM, songs 6 % apart, starting late either way.
- The set's first song opens on its intro (§7, issue 2).

Still to do: offline render checks of §2 in `TESTS.md`, as a CI step with a spectrogram sheet.

## Phase 2: the three reported issues

1. **Issue 2**: done in phase 1.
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
