# Aurix.Studio: licence audit of the reference features

Aurix.Studio is under **GPL-3.0**, as a fork of Prism. Dated 21 December 2026.

## New dependencies

**None.** Beat Loop and the Queue Rack are written for Aurix in Kotlin on libraries it already had:

| Already used | Version | Licence | Source | What it asks |
|---|---|---|---|---|
| AndroidX Media3 | 1.11.1 | Apache-2.0 | github.com/androidx/media | Keep the notice: on the licences page |
| kotlinx.serialization | 1.11.0 | Apache-2.0 | github.com/Kotlin/kotlinx.serialization | Same |
| kotlinx.coroutines | 1.11.0 | Apache-2.0 | github.com/Kotlin/kotlinx.coroutines | Same |
| Jetpack Compose | BOM 2026.09.00 | Apache-2.0 | github.com/androidx/androidx | Same |

Apache-2.0 code may be used in a GPL-3.0 app.

## Where the ideas come from

| Feature | Idea | Written from |
|---|---|---|
| Beat Loop | Looping a stretch of sound is a general function, in samplers and players for decades | Own design. Media3's public source was read to learn how its sink counts time; none of it was copied |
| Queue Rack | Keeping more than one list | Aurix's own `SavedQueue` |

Not done: no app decompiled, no closed or undocumented interface used, no names, icons or screens taken over, no streaming
protection touched.

## Looked at and left out

| Component | Licence question |
|---|---|
| USB audio drivers (libusb and others) | libusb is LGPL-2.1; linking and replacement terms need a review. Not added |
| Rubber Band | GPL-2.0 or later, or commercial. Not needed: Media3's own speed change is used |
| Dolby, Spotify and Apple kits | Closed, under contract. Not possible in a GPL-3.0 app as they are |

## Attribution register

The app's own register is `ui/screens/LicensesPage.kt` (Settings, About, Licences). It needs no new entry. A new library
needs a GPL-3.0 compatible licence and an entry there.

This is an engineer's review, not legal advice.
