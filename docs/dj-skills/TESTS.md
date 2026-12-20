# Test requirements

Every change to the audio path has tests at the first two levels below. A change to how blends or beats sound also
gets the third. These follow the repository's rules: run the classes nearest the change first, report real results,
and run a failed test again alone before blaming the change (`scripts/rerun-failed-tests.sh`).

## 1. Pure unit tests (JVM, no Android)

Synthetic input with known answers. They run in seconds and in CI.

| Area | Must prove | Where |
|---|---|---|
| Beat grid | Clicks at 90, 100, 128 and 150 BPM: every beat found within 10 ms; tempo octave-free; a 2 % wander followed | `BeatTracker`/`BeatClock` tests |
| Bars | A grid with the downbeat on beat 2 gives `barOffset` 1; `barsSure` false on a song with no clear accents | same |
| Sync | `errorMs` is never more than half a beat (or half a bar, with §3) in size; delays from 150 to 1200 ms don't overshoot by more than 20 ms (exists: `BeatSyncTest`) | `BeatSyncTest` |
| Bar sync (§3) | A follower one beat late with sure bars gives an error of one beat, not 0 | `BeatSyncTest` |
| Delay learning (§2) | A simulated pipeline of 300, 700 and 1500 ms: the estimate converges within 3 blends and stays in 200–2000 | new |
| Exit/entry (§5) | Two songs singing in the same bars never get a blend overlapping them when another pair is possible | `DjSegmentPlannerTest`, `DjMovesTest` |
| Set tempo (§6) | No song is asked for more than ±8 %; a song outside the band gets `ECHO_OUT`; pitch stays 1 | new `SetTempoTest` |
| First song (§7) | The first song of a set starts at its first beat; the second starts at its excerpt | new, in `PlaybackService`'s tested helpers |
| Order | Camelot neighbours preferred; never one artist twice running (exists) | `DjSequencerTest` |
| Mashup picks | The songs picked stay while a mashup is being made and the page is reopened (added on `fix/mashup-keeps-songs`) | `MashupScreenTest` |

Rules taken from mixr: test every blend at 90, 128 and 150+ BPM, and at a pair 6 % apart.

## 2. Offline renders, checked as evidence (Claude can't listen)

Render a blend through the real processors in a JVM test (as `LoopChainTest` does) or from a debug build's `OutputTap`
WAV files. Then measure:

- **Beats together:** cross-correlate onset envelopes of the two players in the overlap; the lag must stay under 20 ms
  for at least 90 % of the overlap. Log the worst moment.
- **Bars together:** downbeats of both songs within one beat's 10 %.
- **Loudness across the hand-over:** short-term loudness (3 s) never drops or rises by more than 2 dB.
- **No clipping:** true peak under −1 dBTP.
- **No clicks:** no sample-to-sample jump above 0.3 of full scale at excerpt edges, loops and seeks.
- **No repeat or gap:** the output's length matches the planned length within 5 ms per minute.

Save a spectrogram sheet (both songs and the sum, the overlap marked) as a CI artifact so a person can look.

## 3. Device runs (the "Build check" workflow's emulator jobs)

- `DjBlendAppTest`: a DJ set on a fresh emulator. The log line "really apart" must stay under the limit for every blend.
- `BeatLoopAppTest` and `MashupAppTest`, as they run now.
- New: the first song of a set starts within 2 s of its start (§7), and a set of 5 songs at set tempo holds each speed
  within ±8 % (§6).

## Review steps after a device run (from mixr's mix-quality agent)

1. Read the device job's log from the "Build check" workflow (`gh run view --log`), lines with "really apart".
2. List every blend: its pair, move, tempo ratio, the largest "really apart", and how long it took to come within 20 ms.
3. Flag: errors that swing sign more than twice (oscillation), a blend started off a bar line, a correction past
   `MOST_TRIM`, a song stretched past 8 %.
4. Report what works, what doesn't, and the code to look at. Never say a blend sounded good: say what was measured.
