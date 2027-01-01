# Aurix.Studio's video side — plan and decisions

Branch `fix/music-video-mode`, started 1 January 2027.

## Decided by the owner

- The app opens with "Music or video?" (`ui/ModeChooser.kt`). Music is the app as it was; Video has a home of its own.
- No VLC, as a fallback or otherwise: one player of our own for every format.

## Steps

| Step | What | State |
|---|---|---|
| 1 | Chooser, the switch between the two sides, the video home (YouTube videos) | Built |
| 2 | Videos on the phone: folders, resume, subtitles, gestures | Built |
| 3 | The engine: every format in the same player | Next |
| 4 | YouTube search and home for videos of every kind | Planned |
| 5 | Playlist shelf and "Because you played" | Planned |

## The phone's videos (step 2)

- `data/local/PhoneVideos.kt`: Android's list of the videos, by folder; asks for videos only, and works with "only some" on
  Android 14. `VideoPlaces.kt`: where each was left (not its last seconds). Files are never changed.
- `ui/screens/PhoneVideosScreen.kt`: the video home with its two sides, this phone and YouTube.
- `ui/video/`: the player. `VideoPlayerActivity` has an ExoPlayer and a media session of its own; audio focus keeps it and the
  music apart. `VideoPlayerContent` is the screen without a player (pictures in `PhoneVideosScreenTest`), `VideoGestures` the sums.
- `scripts/video-check.py` plays made-up files of seven formats on an emulator ("Videos and AI DJ on a device").

## The engine (step 3)

One player, Media3's, with parts of our own where Android has none. The listener sees one screen and one set of controls.

1. **Reading the file.** Media3 opens MP4, MKV, WebM, MPEG-TS and FLV itself. For the rest (WMV/ASF, RMVB, old AVI variants) an
   `FfmpegExtractor` of our own reads the file with libavformat and hands its samples to Media3.
2. **Decoding.** The phone's own decoder first: it's fast and spares the battery. Where it has none (MPEG-4 ASP, VC-1, MPEG-2,
   RealVideo, 10-bit files on some phones) a software renderer with libavcodec. The same for sound (AC-3, DTS, WMA).
3. **A player apart from the music's.** The music service carries the DJ, equalizer and crossfade chain; videos never pass
   through it. One coordinator lets only one of the two be heard.
4. **Build.** FFmpeg is compiled by our own workflow, with only the readers and decoders needed (no encoders, no network), for
   arm64-v8a and armeabi-v7a. Its licence (LGPL/GPL) fits this GPL-3.0 app and gets an entry in `LicensesPage.kt`.

What it can't do: files locked by DRM, and damaged files past repair. High-resolution video in software is limited by the
phone's processor.

Checked with one short sample a format, made by FFmpeg itself, in an emulator test: it must open, show a picture, seek and end.
