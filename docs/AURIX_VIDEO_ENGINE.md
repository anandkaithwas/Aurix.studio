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
| 3 | The engine: every format in the same player | Built |
| 4 | YouTube search and home for videos of every kind | Built |
| 5 | Playlist shelf and "Because you played" | Built |

## The phone's videos (step 2)

- `data/local/PhoneVideos.kt`: Android's list of the videos, by folder; asks for videos only, and works with "only some" on
  Android 14. `VideoPlaces.kt`: where each was left (not its last seconds). Files are never changed.
- `ui/screens/PhoneVideosScreen.kt`: the video home with its two sides, this phone and YouTube.
- `ui/video/`: the player. `VideoPlayerActivity` has an ExoPlayer and a media session of its own; audio focus keeps it and the
  music apart. `VideoPlayerContent` is the screen without a player (pictures in `PhoneVideosScreenTest`), `VideoGestures` the sums.
- `scripts/video-check.py` plays made-up files of ten formats on an emulator ("Videos and AI DJ on a device").

## YouTube (step 4)

- `data/video/OnlineVideo.kt`: a video of YouTube's, the kinds the page opens on and the searches behind each (in the four
  languages), and the lists' rules. `OnlineVideos.kt`: asks YouTube through NewPipe's extractor, signed out; Shorts are left out.
- `ui/screens/OnlineVideosScreen.kt`: the page. What's searched for is shown as YouTube has it, in any language.
- The player is the same: a video is a `PhoneVideo` at `prism://watch/<id>`, its picture and sound from
  `AppContainer.watchDataSourceFactory` (streamed, never cached), one on air by its playlist. `StreamResolver.watchPicture`
  picks the tallest picture allowed: the setting's, or what was picked in the player, kept while the app runs.
- After the list's last video, Next goes on with what YouTube has like it. Nothing starts by itself when a video ends.
- YouTube refuses some networks (servers, VPNs). The player says so, with Try again.

## Because you played, because you watched (step 5)

- Music Home: `data/foryou/Because.kt` makes two shelves of new songs, one from the song last listened to and one from a much
  played one by someone else, and "Playlists for you": YouTube's playlists of the artists played most, which play as songs. New
  songs come from YouTube Music, and from the artists Deezer (and Last.fm, for who connected it) put beside the singer; those
  are told only the singer's name. Made again as the app is opened, once an hour at most, and kept on the phone.
- Video side: what YouTube has like the last video really watched (`VideoPlaces.watched`), under the page's first two rows.

## The engine (step 3)

One player, Media3's, with parts of our own where Android has none. The viewer sees one screen and one set of controls.

1. **Reading the file.** Media3 opens MP4, MKV, WebM, MPEG-TS and the like itself. WMV/ASF, RealMedia, AVI, MPEG discs, VOB and
   others (`EngineCodecs.readsFirst`), and whatever Media3 gives up on, are read by FFmpeg (`FileExtractor`).
2. **Decoding.** The phone's own decoder first: it's fast and spares the battery. Where it has none, or stops, FFmpeg decodes on
   the processor (`PictureDecoder`, `SoundDecoder`), up to DTS and TrueHD sound. More than two channels are mixed into two.
3. **Drawing.** What FFmpeg decodes is drawn with OpenGL (`aurixvideo.c`) and its surface let go of at the end, so that the
   phone's decoder can have the screen for the next video.
4. **A player apart from the music's.** Nothing of the DJ, equalizer and crossfade chain touches a video.
5. **The library.** `app/src/main/jniLibs/*/libaurixvideo.so` is built by `tools/video-engine/build.sh` from FFmpeg 7.1.1 as it is
   (LGPL parts only, no encoders, no network) and `aurixvideo.c`. Change either, run the script, and commit what it makes.

Android doesn't count every kind as a video (RMVB): the folder key on the video home opens any file by hand.

What it can't do: files locked by DRM, and damaged files past repair. High-resolution video without the phone's decoder is
limited by its processor. HDR decoded by FFmpeg is shown without tone mapping, and interlaced pictures (some DVDs) aren't
deinterlaced. AV1 needs the phone's decoder.

Checks: `VideoEngineTest` makes films of 16 kinds with ffmpeg and looks at every picture and the sound, seeking, damage and
flushing. It needs the desktop copy: `tools/video-engine/build.sh host`, then `AURIX_VIDEO_LIB=…/host/libaurixvideo.so`.
On an emulator `scripts/video-check.py` plays them in the app.
