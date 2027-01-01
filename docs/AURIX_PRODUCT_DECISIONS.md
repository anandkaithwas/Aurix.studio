# Aurix.Studio — Product Decisions

Permanent decisions. New work that contradicts one needs the owner's word,
recorded here first.

## Identity

- The app is **Aurix.Studio — Your Personal AI DJ & Music Studio**. Prism is
  the underlying GPL-3.0 foundation and is credited (Licences page, README);
  it is not the product identity presented to users.
- Visible text says **Aurix.Studio**, never Prism. Feature names on screen are
  Aurix's own (Open Mic, AI DJ, Duo Mix, Aurix Link, Style Studio desks, …);
  the full mapping table lives in CLAUDE.md.
- Internal identifiers (`Aurix*` classes/components, `aurix_*` string keys,
  Aurix icon drawings) were renamed/redrawn in Dec 2026. Names that are part
  of persisted state stay as they are — see Constraints.

## Retained from Prism (foundation, kept deliberately)

Playback engine and queue, YouTube Music client, library/search, lyrics
providers and word-by-word rendering, downloads, casting and handoff,
Android Auto, TV shell, backup format, Room database and its migrations,
updater (now pointed at Aurix releases), widget system, lock-screen player.

## Redesigned or independently implemented by Aurix

- Studio home (hero + AI DJ / YouTube / AI Equalizer / Mashups tiles above the
  customizable sections), YouTube video page.
- AI DJ as a tab with its own screen and two-deck console; DJ personalities
  (Smooth/Party/Retro/Desi/Chill) steering sequencer weights and blend
  lengths; hand-overs on bar lines (`DjMoves`).
- Mashup Studio (stem separation, beat/bar stretch render, compatibility
  recommendations — the listener always chooses the songs, two to ten of them).
  Video DJ was removed at the owner's request (December 2026).
- AI Equalizer with listening-based tuning; Open Mic vocal removal.
- Beat Loop (in-chain looping, no seeking) and Queue Rack.
- Settings regrouped into four Aurix groups; dark premium default theme;
  skeleton loading rows; hourly home refresh; half-daily release radar.
- Full Aurix icon set (126 redrawn drawings) and six added bundled fonts.

## Removed / dormant

- **Podcasts:** entry points removed Dec 2026 (top-bar button, Library tile,
  settings choice). Code, routes, DB and the stored setting remain so it can
  return in a later update without a migration.
- **Replay page:** removed on purpose (Rewind/recaps/milestones remain).
  **Spotify and Discord:** no code, text, icons or links (only the cleanup
  path in `RetiredAccounts.kt`). **Artist picker:** removed.
- **Support/Ko-fi prompts:** disabled (blank URL); the upstream support card
  does not ship.

## Constraints and licensing

- GPL-3.0-or-later: keep Prism credit and licence text; derivative-work
  obligations apply to the whole app. New code is GPL-3.0.
- Bundled fonts are SIL OFL 1.1 (texts in `assets/licenses/`, entries in
  `LicensesPage.kt`). Models (Spleeter/Beat This!) keep their licences.
- **Never rename persisted identifiers:** `PrismDatabase` (Room identity and
  historical schema fixtures under `com.prism.music…`), preference keys,
  enum names already stored on devices, deep-link schemes (`prism://`),
  look codes in the wild. Legacy reads must keep working.
- Models download from Aurix.Studio's own GitHub release `models-v1`
  (`ModelStore.BASE`, since 1 January 2027). Never delete that release: the
  app in people's hands needs it. Only the beat finder comes from its makers.
- Application ID (`com.aurix.studio`) and signing key never change.
- Nothing is taken from Prism any more: the daily merge (`sync-upstream.yml`)
  was removed on 1 January 2027 at the owner's wish. Aurix goes its own way.
