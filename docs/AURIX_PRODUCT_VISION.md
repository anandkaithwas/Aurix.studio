# Aurix.Studio — Product Vision

**Aurix.Studio — Your Personal AI DJ & Music Studio.**

Aurix.Studio is an Android music player built on the open-source Prism codebase
(GPL-3.0, credited in the app and README). Prism is the **playback foundation** —
the engine, library, lyrics and device plumbing. It is not the product identity.
The product identity is built around three pillars:

| Pillar | Promise | Where it lives in the app |
|---|---|---|
| **LISTEN** | A premium, calm music player: your library, YouTube Music, lyrics, offline, anywhere | Home, Library, Search, player, lock screen, widgets, Android Auto, TV |
| **MIX** | An AI DJ that knows your songs musically and blends them like a DJ | AI DJ tab (two-deck console), DJ personalities, beat synchronisation, intelligent transitions, Beat Loop, Queue Rack |
| **CREATE** | Make new music from your library, on the phone | Mashup Studio (two songs → one track), Video DJ (your clips/photos cut to the beat), Open Mic (voice removal), AI Equalizer |

## Differentiation from Prism

- **Product centre:** Prism is a player with DJ features; Aurix is a DJ/studio
  product that also plays music. The home screen opens with the studio front
  door (Start DJ, Mashup Studio, Video DJ, AI Equalizer, YouTube) instead of a
  conventional feed.
- **Mixing intelligence:** five DJ personalities (Smooth, Party, Retro, Desi,
  Chill) that change the sequencer's actual decisions — key/tempo/energy
  weighting, same-artist medley preference (Desi), tempo tolerance, and blend
  lengths — not just labels.
- **Creation:** offline mashup rendering with voice separation, bar-aligned
  stretching, and user-chosen song pairing (the app never picks the second song
  itself); Video DJ cuts the listener's own media to the mashup's bars.
- **Identity:** Aurix icon set (all 126 drawings redrawn), Aurix design tokens
  (dark studio surfaces, one lit accent), regrouped settings (Studio /
  Playback & controls / Your Music / App & devices), dark premium default.
- **Suggestions:** Hindi, Bhojpuri, Punjabi and Haryanvi music only
  (owner's rule); everything else appears when searched for.

## Design principles

1. **Studio, not app chrome.** Equipment honesty: meters, tempos, keys and
   faders show real readings or nothing. Dark panels (Studio tokens) are dark
   on light pages too.
2. **One lit colour.** A single accent from the artwork/setting carries the UI;
   decorative gradients are reserved for brand moments (hero, DJ console).
3. **Motion with purpose.** Cover flight into the player, slow cover drift,
   2-second Canvas fades, skeleton rows that match the coming layout.
   Reduced-motion settings are honoured everywhere.
4. **No fake controls.** Every button connects to playback, analysis or
   rendering that actually runs. If it cannot work on a phone, it does not ship.
5. **Private by default.** No server, no tracking; history and listening stay
   on the phone. Optional services are opt-in and named.
6. **Credit where due.** Prism/GPL attribution stays in the licence page and
   README; internal persistence names that would break upgrades
   (`PrismDatabase`, stored preference keys, deep-link schemes) are kept and
   documented, not cosmetically renamed.

## Target experience

Open Aurix → the studio front door: resume playing, or start a DJ set in one
tap, or make a mashup. Playback is instant and gapless-aware; the AI DJ orders
the queue musically (key, tempo, energy, phrase) and blends on bar lines; the
mashup studio turns two songs into one rendered track you can keep, share, or
turn into a video. Everything works offline where the media is already on the
phone, and degrades honestly (says why) where it cannot.
