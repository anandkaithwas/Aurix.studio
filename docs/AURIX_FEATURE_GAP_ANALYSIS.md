# Aurix.Studio: feature gap analysis

Each possible feature from [the audit](AURIX_REFERENCE_FEATURE_AUDIT.md), and what was decided.

- **A** already better here: left alone
- **B** here but incomplete: improve it
- **C** missing and worth having: build it on what's there
- **D** missing, not needed
- **E** risk in licensing or in testing: not without settling that first

| Feature | Class | Why |
|---|---|---|
| Crossfade, transitions, Automix | A | Planner, moves, per-beat steering and a transition editor are ahead of what the references describe |
| BPM, beat grid, sync | A | Every beat is heard, so songs that change speed stay together. A second clock would only compete with it |
| Auto DJ | A | By key, tempo and energy, not only by rating or genre |
| Equalizer | A | The AI Equalizer tunes itself; measured curves follow the headphones |
| Spatial sound | A | Works on any stereo song and any headphones; Atmos needs licensed streams and devices |
| Speed and pitch | A | Same reach, each on its own |
| Song or video | A | Songs first, by the owner's rule |
| Listening together | A | Sync Party and Duo Mix, without an account |
| Keeping the queue | B, then C | One queue was kept well; a second one replaced it for good. **Queue Rack** uses the same stored form |
| Looping on the beat, A-B repeat | C | Missing. **Beat Loop** uses `BeatClock`, inside the player's own chain |
| Typed or spoken DJ requests | D for now | Voice search and the energy pads cover most of it |
| Samples-style feed | D | Peak Moment and Video DJ are Aurix's own answer |
| Hand-drawn parametric bands | D | For few listeners; profiles can be imported already |
| Song bookmarks | D | Podcasts keep their place; Peak Moment marks a song's spot |
| NAS and server libraries | D | Large, and few of this app's listeners would use it |
| Bit-perfect USB | E | Android 14 has an official way (`AudioMixerAttributes`), optional for phone makers, and it switches off volume, EQ, loudness and blends. It can't be checked without a USB DAC, so it wasn't built on trust |
| Own USB driver | E | Needs low-level code, and the known libraries need a licence review |
| Live stems in DJ blends | E (technical) | Separating one song takes tens of seconds to minutes of processor time. Possible later with stems made ahead |
| Atmos, hi-res streaming | E | Only through licensed services and their own players |

## Priority

| | Value | Sound | Reliability | Fits the DJ work | Simple |
|---|---|---|---|---|---|
| Queue Rack | High: no more lost queues | No effect | Uses the tested queue file format | Yes | Yes |
| Beat Loop | High for DJ use, dance, learning a song | Exact, no gap | Let go of, playback is as before | Uses `BeatClock` | One processor |

## Compared before building: how to loop

| Way | Verdict |
|---|---|
| Seek back at the end of the loop | An audible gap each time round, and it adds up |
| Cut the song into clips in the queue | Breaks the queue, history and the car's list |
| A second player taking turns | A second playback path, which the task forbids, and drift to manage |
| **Give the sound again inside the effects chain** | Exact to the sample, nothing to drift, and the chain already puts the player's clock right for trimmed silence |
