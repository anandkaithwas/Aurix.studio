# Recommended algorithms

Each one is written for Aurix's own classes and extends them. None replaces `Mix`, `DjMoves`, `BeatSynchronizer` or the
crossfade. Times are in ms. "Beat" means a beat by the song's own `BeatClock`.

## 1. What already stays as it is

- **Beats as heard** (`BeatTracker` → `BeatMap` → `BeatClock`): two passes of a best path, tempo every second over 10 s,
  beats on onsets. This is better than one tempo per song (which FireTheDJ and mixr both use for the grid). Keep it.
- **Neural beats for mashups** (`mashup/BeatFinder`, Beat This!, MIT). Keep it.
- **Octave-free tempo** (85 ≈ 170): `listOf(1.0, 2.0, 0.5)` in `BeatSynchronizer` and in FireTheDJ's `tempoMultiple`
  agree. Keep it.
- **Proportional trim with a speed cap** (`MOST_TRIM` 0.03, `MOST_STEP` 0.012, `EARLY_TRIM` 0.08) and counting
  corrections still in the pipeline. Keep the controller; §2 changes only its delay figure.

## 2. Learn each phone's speed-change delay

**Problem.** A speed set on the player is heard later: Sonic's buffers, the 750 ms PCM buffer at the end of Media3's
`AudioProcessingPipeline`, then the audio track. `BeatSynchronizer` assumes 1 s for all phones (`PIPE_MS`). If the real
delay is shorter it under-corrects; if longer it overshoots, as seen once (100 ms ahead → 71 ms behind).

**Idea (from FireTheDJ's PhaseLock, rewritten).** Measure the delay instead of assuming it:

```
when a blend starts, record t0 and the trim asked
watch errorMs(leader, follower) on each tick
the trim reaches the ear when d(error)/dt changes by ≈ trim × beatPeriod / beatPeriod per second
delay = that time − t0
keep a running estimate: est = est + 0.3 × (delay − est), clamped to 200…2000 ms
store it per device (DataStore), used as PIPE_MS from the next blend on
```

Simpler and as good: `OutputTap` in debug builds already records what each player hands its audio track on one clock.
A device test can find the lag between a speed change and its effect in the recording, and log it. Do that first to
learn the spread across phones; build the in-app estimate only if the spread is wide.

**Bounds.** Never learn from a tick where `steered` is false (beats unclear) or during a jump. Reset on output change
(Bluetooth adds its own delay, but that delay is the same for both songs and doesn't matter here).

## 3. Measure the error to the bar line where bars are sure

```
off   = (followerBeat − follower0) − perBeat × (leaderBeat − leader0)     // beats, as now
if both BeatClocks have barsSure and perBeat == 1:
    period = beatsPerBar (4)
    off    = off − period × round(off / period)                           // shortest way to the nearest bar line
else:
    off    = off − round(off)                                            // nearest beat, as now
errorMs = off × follower.periodAt(followerMs)
```

The proportional trim can't close more than about a beat, so an error of 1–2 beats goes through `jumpTo` (while the
incoming song is still silent) or the move falls back to `FILTER_OUT`/`ECHO_OUT`. This is mixr's
`phase_align_advance` + `bar_offset_beats` done in one step.

## 4. Singing per bar

FireTheDJ estimates, per bar, how much a bar sounds like singing. Aurix can do this from the band energies it already
computes (`VideoSync.bandFeatures`), with no new pass:

```
voiceBand = energy 300 Hz – 3.4 kHz, minus the part explained by drums (onset frames)
sung[bar] = median over the bar of voiceBand / (all bands), as a z-score against the whole song, squashed to 0…1
```

Rough on purpose. Use it only as a cost, never to cut. Mashups already have the real voice stem and don't need it.

## 5. Choose the exit bar and the entry bar together

Inside `DjSegmentPlanner` (excerpt choice) and `DjMoves` (move choice), score each pair rather than each side alone:

```
for exitBar in A's excerpt end ± 2 phrases (16 beats):
  for entryBar in B's excerpt start ± 2 phrases:
    for move in DjMoves' allowed moves for this pair:
      score = phraseFit(exitBar, entryBar)          // both on a 16-beat phrase line
            − 3.0 × overlap(sungA, sungB, move)      // both singing while both are heard
            − stretchCost(tempoA, tempoB)            // within MAX_STRETCH, cheaper when closer
            + keyFit(keyA, keyB)                     // Camelot, as DjSequencer
            − |excerptLength − 75 s| / 30 s          // keep the pace of a set
keep the best; if none scores above a floor, fall back to today's choice
```

Bounded: at most 5 × 5 × 3 = 75 pairs, plain arithmetic, done once per song ahead of time.

## 6. Set tempo (for the continuous stream, issue 1)

In the DJ sets you sent, one tempo holds for long stretches and the songs change every 60–90 s. Aurix brings each song
back to its own speed after a blend (`settleFrom`, `SETTLE_MS`). In the proposed mode, songs stay at the set's tempo:

```
setBpm = the tempo band of the first song (folded octave-free)
for each next song: its speed = setBpm / songBpm (folded), only if |speed − 1| ≤ MAX_STRETCH (0.08)
DjSequencer prefers songs within that band (tempo cost already in its score)
a song outside the band: change the set's tempo on purpose, with ECHO_OUT (a clean start at its own tempo),
  never by stretching past 8 %
pitch stays (Sonic's speed with pitch 1), so voices don't sound chipmunked
```

8 % is the limit at which a voice starts to sound wrong. FireTheDJ uses the same figure. Bollywood film songs span
roughly 75–135 BPM, so a set tempo works in bands (for example 86–95, 96–110, 120–132), as the sets you sent do.

## 7. The set's first song

```
if this is the first song of a DJ set (no song before it in the set):
   start at its first beat (MixTempo.firstSoundMs, then BeatClock's first trusted beat)
   play its intro; its excerpt ends where planned (the Peak Moment comes later, inside the excerpt or just after)
else: as now (seek to the excerpt's start)
```

## 8. Keep two loud songs from clipping

When two songs overlap, the sum can go past full scale. Aurix's equal-power curve already holds the overall loudness.
Add a check (test, not a limiter) that the sum stays under −1 dBTP in the overlap at the loudness levels the sets you
sent have (−10 to −7.6 dB RMS). Add a limiter only if the check fails on real songs.
