# Aurix.Studio: implementation report, reference features

21 December 2026, branch `fix/reference-features`, on top of `aurix-rebrand-complete`. Read with
[the audit](AURIX_REFERENCE_FEATURE_AUDIT.md), [the gap analysis](AURIX_FEATURE_GAP_ANALYSIS.md) and
[the licence audit](LICENSE_AUDIT.md).

## Already better here, and left alone

The transition planner, the crossfade engine, DJ moves and saved transitions; the beat tracking (`BeatTracker`,
`BeatClock`); the AI DJ's order and choice of parts; the AI Equalizer and headphone curves; Aurix Surround; speed and pitch;
song or video; Sync Party and Duo Mix. Compared one by one in the gap analysis.

## Newly made

### Beat Loop
In the player's menu. Loops the next 4, 8, 16 or 32 beats, or from one place to another marked by ear (put on the nearest
beat where the beat is clear), up to 1 minute.

- `LoopCore` gives the kept sound again inside the effects chain. It doesn't seek and needs no second player: each round is
  the same number of frames, joined over 6 ms so that it doesn't click.
- `BeatLoop` places it by `BeatClock`, so it also fits songs whose speed changes. No second beat clock was made.
- The player's place waits at the loop's end, so the next song, a blend and the play count don't start early. The screen and
  the lyrics show where the song is really heard.
- Not offered for live streams, episodes, music videos, casting, or while following a Sync Party.

### Queue Rack
A button in the queue. The last 10 queues moved on from are kept whole: songs, order, shuffle, repeat, songs queued by hand,
and the place in the song. A tap goes back; the queue playing takes its place on the rack. One song tapped by itself isn't
kept. Uses the same stored form as the playing queue, and is part of a backup's history.

## Improved

**Beat steering in DJ blends** (`BeatSynchronizer`, same role and interface). A device run showed a song pushed from 100 ms
ahead to 71 ms behind: a change of speed takes up to a second to be heard, and 0.3 s had been taken for granted. Corrections
still on their way are now counted.

## Left out on purpose

Bit-perfect USB, a USB driver, live stems in DJ blends, Atmos and hi-res streaming, network libraries, a Samples feed,
hand-drawn EQ bands, typed DJ requests. Reasons in the gap analysis.

## Files

Added: `playback/LoopCore.kt`, `LoopProcessor.kt`, `BeatLoop.kt`, `QueueRack.kt`; `ui/player/BeatLoopSheet.kt`,
`QueueRackSheet.kt`; tests `LoopCoreTest`, `BeatLoopTest`, `LoopChainTest`, `QueueRackTest`, `BeatLoopAppTest` (device);
these four documents.

Changed: `EdgeSilenceProcessor.kt` (its chain takes the loop off the player's count), `PlaybackService.kt`,
`PlayerConnection.kt`, `BeatSynchronizer.kt`, `AppContainer.kt`, `Backup.kt`, `Settings.kt` (one menu action),
`PlayerOptions.kt`, `NowPlaying.kt`, `PlayerQueue.kt`, the texts in 32 languages, `BeatSyncTest`, `MashupScreenTest`,
`mashup-check.yml`, `CLAUDE.md`.

## Dependencies and licences

None added. All code is new and under the app's GPL-3.0. No database change.

## Tests and results

Run on GitHub Actions: build-check run 50670108858 and the device check 50670108865, on 21 December 2026.

| Check | Result |
|---|---|
| Android debug build | Passed |
| All unit tests | Passed (the job reruns any failed test on its own, and the job passed) |
| New: `LoopCoreTest` (8), `BeatLoopTest` (5), `LoopChainTest` (4, in Media3's own processor pipeline), `QueueRackTest` (4), screen tests in `MashupScreenTest` (2), `BeatSyncTest` (+1, 19 in all) | Passed |
| Device, `BeatLoopAppTest` | Passed. 4 beats of a song swaying 2 %, start and end 9 and 11 ms off its real beats. 18 rounds in 45 s, past the player's 30 s stuck-player limit, no error. Kept going after a speed change. After it, 8,017 ms of song in 8,001 ms. Back from the Queue Rack at 43,056 ms, left at 43,016 |
| Device, `DjBlendAppTest` | Passed, 2 sets. True beats apart: typically 5 to 20 ms. The worst after the first reading was 54 ms, closing to 20 ms or less within about 3 s. The first reading of a blend was up to 272 ms off |
| Device, `MashupAppTest` | Passed, 28 of 28 bars with the drum in place, both videos made |

Along the way, also seen and fixed:
- A blend swung past the beat, caught on a device.
- My first chain test expected the output to stop at an exact frame.

Two old tests (`LookTest`, `CastNoRunAheadTest`) failed once each on timing and passed when run alone.

## What the task asked to test, and where

| Asked | Covered by |
|---|---|
| Normal playback, untouched sound | `LoopCoreTest`, `GaplessChainTest`, `EdgeSilenceTest`, device run |
| Rapid track switching | Existing `MixBlendTest`, `SkipFadeTest` |
| Queue restoration | `QueueRackTest`, `QueuePlaceTest`, `QueueResumeTest`, device run |
| Beat synchronisation, tempo changes | `BeatSyncTest`, device run with a song that sways by 2 % |
| Transitions and crossfades | `MixBlendTest`, `DjMovesTest`, device run |
| Interruption, audio focus, decoder failures, buffering | Existing tests only; no code of theirs was changed |
| Background playback | Existing tests only |
| Clipping | The loop gives back the song's own samples; a join is an average of two of them, so it can't be louder |
| Memory | A loop keeps its own sound only: about 10 MB for a minute of CD-quality stereo, let go of after. Worked out, not measured |
| CPU | Not measured for the loop by itself. It copies bytes; only the 6 ms join is computed |

## Limits

- Tried on an emulator with made-up songs, not on a phone, with real Hindi songs, or by ear.
- The notification's and the car's progress bar stand at the loop's end while a loop goes round; the app's own is right.
- The equalizer works on a loop live; Open Mic switched on or off during one is heard once the loop ends.
- A change of speed during a loop starts it over, after about a third of a second.
- The Queue Rack isn't in the TV screens.
- The first second or so of a DJ blend can still be up to about 0.3 s off on the emulator, while the next song is quiet.

## Aurix identity pass (icons, defaults)

- **All 126 drawings in `design/icons/` redrawn** in Aurix's own geometry (chamfered/faceted forms, play-diamond accents): tab bar and top-bar icons first, then the full set. Meanings, filled twins and mirror behaviour preserved; the generator and packs are unchanged.
- **Fresh Home order:** Jump In → **Recently played** → Holiday → Aurix Mixes (the reference layout's order), under the studio hero and feature tiles.
- **Player gestures (Aurix defaults):** swipe up on the cover opens the **lyrics** (was queue), long-press opens the **menu** (was nothing); double-tap sides-seek unchanged.
- **Player buttons:** Sing joins the default row (Lyrics · Video · Sing · Queue).
- Podcasts' button and Library tile removed for now (feature code and stored setting remain; see `HomeChoices`).
