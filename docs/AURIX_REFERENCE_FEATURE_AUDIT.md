# Aurix.Studio: reference feature audit

Made on 21 December 2026, before any code for it was written. Nine music apps were looked at for what sets each apart, from
their public pages only (store listings, product pages, help pages). No app was installed, decompiled or taken apart, and
no code, design, name or artwork was taken from any of them.

## What each reference says it does

| App | What sets it apart | Where it says so |
|---|---|---|
| Poweramp | Parametric equalizer, sound settings per output, hi-res output, its own USB path that goes round Android's mixer | powerampapp.com |
| Musicolet | Several queues side by side (its page doesn't say how many, or what each keeps) | krosbits.in/musicolet |
| AIMP | Speed and pitch, A-B repeat, bookmarks | Google Play |
| GoneMAD | Auto DJ as endless playback, smart playlists, gestures | Google Play |
| USB Audio Player PRO | Its own USB driver, bit-perfect output, network libraries | Google Play |
| Spotify | An AI DJ that takes typed or spoken requests and changes mood on a tap | support.spotify.com |
| YouTube Music | Switching between song and video, mixes and charts. Its store page doesn't mention Samples | Google Play |
| Apple Music | Dolby Atmos, lossless up to 24-bit/192 kHz, shared playlists, SharePlay | Google Play |
| djay | Automix AI, and a looper that keeps up to 8 loops on the beat. Its Android page doesn't describe Neural Mix | algoriddim.com/djay-android |

Where a claim in the task (djay's Neural Mix, YouTube Music's Samples) wasn't on the official Android page, that is said
above and not assumed.

## What Aurix already has (read in the source)

| Area | In Aurix | Files |
|---|---|---|
| Playback | One Media3 1.11.1 ExoPlayer, a second one only during blends. Float output for hi-res files | `playback/PlaybackService.kt` |
| Equalizer | 10 bands, bass and loudness; AI Equalizer; parametric correction curves per headphone, imported or from AutoEq, switched on as they're plugged in | `AiEq.kt`, `ParametricEq.kt`, `data/HeadphoneEq.kt` |
| Spatial sound | Own spatializer for any stereo song and any headphones | `SpatialAudioProcessor.kt` |
| Blends | Planner, DJ moves, crossfade engine, saved transitions per playlist, an editor | `Mix.kt`, `MixMoves.kt`, `DjMoves.kt`, `Transitions.kt` |
| Beats | Each song's beats heard one by one; blends steered by them | `BeatTracker.kt`, `BeatClock.kt`, `BeatSynchronizer.kt` |
| AI DJ | Orders a queue by key, tempo and energy; plays the best part of each song | `DjSequencer.kt`, `DjSegmentPlanner.kt` |
| Stem separation | On the phone: Open Mic (voice out), mashups (one voice over the other's music) | `playback/sing/`, `playback/mashup/` |
| Speed and pitch | 0.5 to 2x and 12 semitones either way, each on its own | `ui/player/SpeedPitch.kt` |
| Discovery | Mixes, radio, Fresh Drops, Peak Moment; skips are learned from; four languages only | `data/foryou/` |
| Smart playlists | By tempo, key, energy, plays, tags | `data/SmartPlaylists.kt` |
| Outputs and sharing | DLNA and Google Cast, Aurix Link, Sync Party, Duo Mix | `connect/`, `playback/together/`, `data/blend/` |
| Queue | One queue, kept across restarts with its place, order, shuffle and repeat | `QueueState.kt`, `QueuePlace.kt` |

Incomplete or missing, as found: no loop or A-B repeat anywhere; only one queue, so starting another list lost the first;
no bit-perfect USB output; the DJ's blends don't use separated stems.

## Feature matrix

| Reference | What it does | In Aurix now | Gap | Proposed |
|---|---|---|---|---|
| Poweramp | Parametric EQ, per-device sound | AI EQ, 10 bands, headphone curves per device | No hand-drawn parametric bands | None: the AI EQ and measured curves do this for the listener |
| Poweramp | Hi-res, routing | Float output, output picker | Goes through Android's mixer | See USB below |
| Musicolet | Several queues | One | **Yes** | **Queue Rack** |
| AIMP | Speed and pitch | The same | None | None |
| AIMP | A-B repeat | None | **Yes** | **Beat Loop** |
| AIMP | Bookmarks | Podcasts keep their place; Peak Moment marks one spot in a song | Small | None |
| GoneMAD | Auto DJ | AI DJ | None | None |
| UAPP | USB bit-perfect | None | Yes | Needs a USB DAC to test: not built |
| UAPP | Network libraries | Plays *to* DLNA, not from it | Yes | Not for this audience |
| Spotify | DJ requests | Energy pads, New set, voice search | Small | None now |
| YouTube Music | Song or video | The same, songs first | None | None |
| YouTube Music | Samples | Peak Moment, Video DJ | Small | None |
| Apple Music | Atmos, lossless | Aurix Surround; own lossless files | Needs licensed streams | None |
| Apple Music | Listening together | Sync Party, Duo Mix | None | None |
| djay | Automix | AI DJ with its own moves | None | None |
| djay | Beat-matched looper | None | **Yes** | **Beat Loop** |
| djay | Stems in the mix | Stems in mashups only | Yes | Too heavy to do live on ordinary phones yet |
