# Aurix DJ engineering skills

Research for the AI DJ, Mashup and Video DJ (21 December 2026). This folder and `.claude/skills/aurix-*` are documents
only: nothing here changes the app.

| File | What it holds |
|---|---|
| `README.md` | What to adopt, what not to, and the skills index |
| `REFERENCE_MAP.md` | The six repositories: licence, what they hold, which Aurix file each idea maps to |
| `ALGORITHMS.md` | The recommended algorithms, written for Aurix's own classes |
| `TESTS.md` | Test requirements for every audio change |
| `ROADMAP.md` | Order of work, including the three issues reported with the videos |

## What can genuinely improve Aurix

Ranked by how much they help beats stay together, which comes before any new effect.

1. **Measure each phone's speed-change delay instead of assuming it.** `BeatSynchronizer` counts corrections still on
   their way over a fixed `PIPE_MS = 1000`. FireTheDJ's `PhaseLock` learns what a nudge really costs on the device it runs
   on (it started at -15 ms and found 30–40 ms on a Moto G64). Keep Aurix's controller, and learn the delay per device
   from `OutputTap`. → `ALGORITHMS.md` §2.
2. **Line up bars, not only beats.** mixr checks the beat phase and the bar offset separately
   (`phase_align_advance`, `bar_offset_beats`). Aurix's `BeatSynchronizer.errorMs` already takes the shortest way to the
   nearest *beat*. So a song that slips by a whole beat would be steered onto the wrong beat and held there: in time,
   but a beat out of the bar. Aurix has `barOffset` and `barsSure` in `BeatClock`. Where the bars are sure, the error
   should be measured to the nearest bar line. → `ALGORITHMS.md` §3.
3. **Don't let two voices sing at once.** FireTheDJ scores every bar for singing and charges a cost when both songs sing
   in an overlap (`BOTH_SINGING_COST`). Aurix's `DjSegmentPlanner` ranks only energy and bass. A per-bar voice score
   from the band energies Aurix already computes would let the exit and entry bars avoid a clash.
4. **Choose exit and entry bars together.** FireTheDJ's `TransitionPlanner` searches move × exit bar × entry bar.
   Aurix picks the excerpt first, then the move (`DjMoves`). Scoring the pair as one choice fits *inside*
   `DjSegmentPlanner`/`DjMoves`. It doesn't replace either of them.
5. **A set tempo, as in the three DJ sets you sent.** They hold one tempo (about 128, or 86–99) for many songs, changing
   songs every 60–90 s. Aurix returns each song to its own speed after every blend. A "hold the set's tempo" choice is
   the core of issue 1. Neither reference repository has it: FireTheDJ settles each song at its own tempo too.
6. **The set's first song opens on its intro.** FireTheDJ opens a set on purpose (`DoubleStart`). Aurix seeks the first
   song to its Peak Moment like every other song (`startDjSegmentIfFresh`), which is issue 2.
7. **How Claude checks sound it can't hear** (sound-skill, MIT). Render offline, then check numbers and spectrogram
   sheets: onsets lined up, loudness, true peak, clicks at edges. That becomes the method in `TESTS.md`.
8. **A mix-quality review agent** (mixr's `mix-quality`). It reads device logs for phase offsets, oscillating
   corrections and late triggers. This becomes the `aurix-dj-review` steps in `aurix-audio-testing`.
9. **Test at several tempos** (mixr's rule: 90, 128, 150+). Aurix's blend tests mostly use one tempo.

## What should not be adopted

| Idea | Why not |
|---|---|
| FireTheDJ's stems (Demucs over ONNX Runtime) | A large new library plus model weights; heavy on memory, battery and heat on cheap phones. Beat accuracy comes first. Look at it again only after a licence check of the weights, and only behind a switch. |
| FireTheDJ's effect recipes (backspin, scratch, gate build, phaser, flanger, lo-fi, SFX, word play) | Effects before sync accuracy. Aurix's `DjMoves` (bass swap, filter out, echo out) already covers what a blend needs. |
| FireTheDJ's `MixEngine` and `EnginePlayer` | Its own two-deck engine in place of Aurix's main player, tail player and `Mix`: it would replace working parts. Built on Media3 1.4.1; Aurix is on 1.11.1. |
| Copying FireTheDJ code at all, for now | GPL-3.0 is compatible with Aurix, but your rules ask for a separate licence review and your approval before any GPL code comes in. Ideas are written fresh here. A port would also need credit in `LicensesPage.kt`. |
| mixr's Rust engine | Desktop code (cpal, terminal UI, Beatport). Only its rules and tests carry over, as ideas. |
| Auret | CC BY-NC 4.0: not GPL-compatible and non-commercial. macOS `afplay` scripts. Nothing taken. |
| dsp-synth-expert | No licence, so all rights reserved. About synthesizers, not DJ mixing. Nothing taken. |
| skills_feed | A collection of other people's skills, each with its own licence. None found fit an Android DJ engine. The closest were Media3 Cast, web audio DSP and beat-synced video editing. Nothing taken. |
| Any web-only or Python audio library inside the app | Python stays in CI checks only. The app keeps to Kotlin on Media3. |

## Skills index

They are in `.claude/skills/`, so Claude Code loads them when working in this repository.

| Skill | Use it when working on |
|---|---|
| `aurix-beat-grid` | BPM, beat tracking, downbeats, bars (`MixTempo`, `BeatTracker`, `BeatClock`, `mashup/BarGrid`, `mashup/BeatFinder`) |
| `aurix-beat-sync` | Keeping two songs' beats together (`BeatSynchronizer`, `ShiftProcessor`, `Mix`'s tail player) |
| `aurix-time-stretch` | Speed and key changes (Media3 Sonic, `SpeedOutput`, `mashup/Stretch` WSOLA) |
| `aurix-harmonic-mixing` | Keys, Camelot, set order (`MusicKey`, `DjSequencer`, `MashupMatch`) |
| `aurix-transitions` | Crossfades, DJ moves, EQ, filters and effects (`Mix`, `DjMoves`, `MixMoves`, `TransitionFx`, `AiEq`) |
| `aurix-dj-set` | Excerpts, set order, set tempo, the continuous stream (`DjSegmentPlanner`, `DjSequencer`, `PlaybackService`) |
| `aurix-android-audio` | The audio path, processors, threads, cheap phones (`PlaybackService`, `*Processor`, `PlayerBuffers`) |
| `aurix-audio-testing` | Proving a change: unit tests, offline renders, device runs, CI |
