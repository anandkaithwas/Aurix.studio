---
paths:
  - "app/src/main/java/com/aurix/studio/ui/**/*.kt"
  - "app/src/main/java/com/aurix/studio/widget/**/*.kt"
  - "app/src/main/res/**/*.xml"
---

# Aurix.Studio screens

## This app's design system

- Users choose corners, spacing, shapes, fonts and contrast. Read them from `LocalUi.current` (`ui/theme/Tokens.kt`):
  `card`, `tile`, `songArt`, `albumArt`, `button`, `r()`, `gap()`. A fixed corner or gap ignores their setting.
- Colours come from `MaterialTheme.colorScheme` with `ink2`, `ink3` and `hairline` (`ui/theme/Spectrum.kt`).
- `PrismTheme`, `PrismUi` and `PrismTokens` are internal names. Use them as they are.
- Honour `LocalUi.current.reduceMotion`.
- Use `LocalWindowLayout` for tablets and wide screens. TV has its own screens in `ui/tv/`, used with a remote: focus
  must be visible and reach every control.
- No fixed text in code: use `tr(R.string.…)` and add it to every language.
- After changing a background, run `BackdropRenderTest` and look at `app/build/backdrop-previews/`.
- Player screens redraw often. Don't read the playback position high up in the tree.

## Structure

- Screens show state and send events. Business logic, storage and network stay out of composables.
- Pass state down and events up. Keep screen state in one immutable class where the screen already works that way.
- Reuse an existing component before writing a new one. Move a pattern into a shared component at its second use.
- Add no UI library without asking.

## Every screen

- Handles loading, empty, error and success. An error says what happened and what to do next.
- Works in every theme the app has, at 320 dp width, and with 1.5x text. Nothing is cut off, overlaps or sits under the
  system bars or the keyboard.
- Touch targets are at least 48 dp. Icons that act have a content description; decorative ones have `null`.
- Text contrast is at least 4.5:1. Colour is never the only sign of a state.
- Long lists use lazy layouts with stable keys.

## Look and motion

- Material 3 is the base, not the finished look. Stay inside this app's own identity.
- Motion explains a change (what opened, what moved). Keep it short, interruptible, and respect reduced motion.

## Before saying it is done

Look at the screen itself, as a preview, render or screenshot, in each theme. If you couldn't see it, say so.
