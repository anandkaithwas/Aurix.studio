# The Vibe Crate

More Vibes for Aurix.Studio, listed in the app under **Settings → Style Studio → Vibes → Vibe Crate**: the studio's own, and
those listeners add. The app carries this folder's `index.json` with it, and downloads a newer one only when someone taps
**Refresh the list**; a Vibe's file is downloaded only when someone uses it. Every Vibe shows as a preview first, and can
only change how Aurix.Studio looks: never accounts, playback or anything else.

## Add yours

1. Make your Vibe in Aurix.Studio, then save it: **Style Studio → Vibes → Save as a Vibe**.
2. On its card, tap **⋯ → Share → Send as text**, and copy the code (it starts with `AURIXLOOK1:`).
3. Add an entry to the end of `looks` in [`index.json`](index.json):

   ```json
   {
     "id": "your-vibe-name",
     "name": "Your Vibe's Name",
     "by": "your-github-name",
     "note": "What it is, in a few words",
     "code": "AURIXLOOK1:…"
   }
   ```

   - `id`: lowercase letters, digits and hyphens, up to 40 characters, not used by another Vibe.
   - `name`: up to 40 characters. `note`: up to 80.
4. Open a pull request. Each Vibe is looked at before it's added.

### A Vibe with its own photos

Codes leave out background photos. To include them, use **Share → Send as a file** with **Include its photos** on,
name the file `<id>.aurixlook`, add it to this folder, and add `"file": "<id>.aurixlook"` to your entry (keep the
`code` too: Aurix.Studio draws the Vibe's card from it). Files can be up to 8 MB. Only include photos you took or may share.
Fonts can't be added here.

### The studio's own

Entries without a `by` are Aurix.Studio's. `tools/vibe_crate.py` writes them: change them there, raise `EDITION`, and run it.

### Checks

`ThemeGalleryTest` (in `app/src/test`) reads this folder: every entry needs a unique, valid id, a code that reads as a
Vibe holding only look settings, and its file when it names one. Run `./gradlew :app:testDebugUnitTest --tests
com.aurix.studio.ThemeGalleryTest` before opening the pull request.
