# Repository reference map

All six were cloned and read on 21 December 2026. "Taken" means an idea, described in our own words. No code was
copied.

| Repository | Licence | GPL-3.0 compatible | Stack | Taken |
|---|---|---|---|---|
| suryablaze02-byte/FireTheDJ | GPL-3.0 | Yes (needs your approval and a `LicensesPage.kt` entry before any code is ported) | Android, Kotlin, Media3 1.4.1, NewPipe, ONNX Runtime 1.20 | Ideas: PhaseLock, TransitionPlanner scoring, voice-per-bar, set opener, tests |
| chris-mclennan/mixr | MIT OR Apache-2.0 | Yes | Rust, desktop terminal app | Ideas: bar offset, audio rules, review agents, tempo test ranges |
| Mariosbro82/Auret | CC BY-NC 4.0 | No | macOS, Node, afplay | Nothing |
| liorfrenkel/dsp-synth-expert | None (all rights reserved) | No | Claude plugin, prose | Nothing |
| NeverSight/skills_feed | None for the collection; each skill has its own | Per skill | Index of about 135,000 SKILL.md files | Nothing |
| ruminoob/sound-skill | MIT | Yes | Claude skill, Python (numpy, scipy) | The method of checking sound by measurement |

## FireTheDJ, file by file

| FireTheDJ | What it does | Aurix's counterpart | Verdict |
|---|---|---|---|
| `dj/PhaseLock.kt` | Measures with speed untouched for 200 ms, closes the gap with one nudge of known length, settles 700 ms, learns the nudge's real cost | `BeatSynchronizer` (continuous proportional trim, in-flight count over `PIPE_MS`) | Adopt the learning of the device's delay; keep Aurix's controller |
| `dj/TransitionPlanner.kt` | Searches recipe × exit bar × entry bar; scores pace, structure, both singing, key, stretch | `DjSegmentPlanner` + `DjMoves` + `MixMoves` | Adopt the joint exit/entry scoring and the singing cost, inside Aurix's classes |
| `analysis/BeatAnalyzer.kt` | Tempo, beat grid, downbeat, phrase grid, sections, singing per bar, local tempo | `MixTempo`, `BeatTracker`, `BeatClock`, `mashup/BeatFinder` (Beat This!) | Aurix's is stronger (beats as heard, a neural beat finder). Take only singing per bar |
| `analysis/HarmonyAnalyzer.kt`, `Camelot` | Key and Camelot | `MusicKey`, `DjSequencer` | Already there |
| `dj/SetPlanner.kt`, `SetBuilder.kt` | Next-song choice by tempo, key, energy, time of day | `DjSequencer` (greedy then 2-opt), `DjFlow` | Already there; nothing to add |
| `dj/DoubleStart.kt` | Opens a set mashup-style: one song's beat, the other's voice | First song of a set (`startDjSegmentIfFresh`) | Take the idea that the opener is planned separately; not the stems it needs |
| `dj/MixRecipes.kt`, `fx/*`, `SfxDressing`, `WordPlay` | Many effect recipes | `DjMoves`, `TransitionFx` | Don't adopt (effects before sync) |
| `dj/stems/*` | Demucs separation on the phone | Mashup's voice stem | Don't adopt now (size, heat, licence of the weights) |
| `dj/MixEngine.kt`, `EnginePlayer.kt` | Its own two-deck engine | `Mix`, tail player, `PlaybackService` | Don't adopt (would replace working parts) |
| Tests: `PhaseLockTest`, `PlannerTest`, `BeatAnalyzerTest`, `HarmonyTest`, `FxChainTest` | Pure JVM tests on synthetic audio | `BeatSyncTest`, `DjMovesTest`, `DjSegmentPlannerTest`, `DjSequencerTest` | Adopt the style: synthetic clicks at known tempos, simulated delays |

## mixr

| mixr | Verdict |
|---|---|
| `.claude/rules/audio.md`: the audio callback never allocates, logs or locks for long; phase by signed shortest path; test crossfades at 90, 128 and 150+ BPM; a grid corrected at play time is never saved | Adopt as rules in `aurix-android-audio` and `aurix-audio-testing` |
| `beat_grid.rs`: `phase_align_advance`, `bar_offset_beats` | Idea for `ALGORITHMS.md` §3 |
| `.claude/agents/mix-quality.md`: reads logs for phase offsets, BPM accuracy, trigger timing, oscillation | Adopted as review steps in `aurix-audio-testing` |
| `.claude/agents/dsp-designer.md`, `performance-profiler.md`, `test-writer.md` | Their checklists inform the skills; desktop specifics dropped |
| `.claude/skills/dj.md`, `mix.md` | Tied to its terminal app and Beatport; not useful |

## sound-skill

`sound/SKILL.md` makes sounds in Python, which Aurix doesn't need. Its method does carry over, because Claude can't
listen either: describe the target in words, render it, then check it as evidence (onset alignment, loudness, true peak,
edges, a spectrogram sheet). The method is in `aurix-audio-testing`. No script is taken into the app.

## Libraries already in Aurix that these ideas rely on

- Media3 1.11.1 (Sonic speed and pitch, `AudioProcessor` chain), Apache-2.0.
- Beat This! (small model, in `mashup/BeatFinder`). Already listed on the licences page.

No new library is needed for anything in `ROADMAP.md` phases 1–3.
