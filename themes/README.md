# Community Looks

Looks people made and shared, listed in Aurix.Studio under **Settings → Appearance → Looks → From the community**. Aurix.Studio
downloads this folder's `index.json` only when someone opens that list, and a Look's file only when someone uses it.
Every Look shows as a preview first, and a Look can only change how Aurix.Studio looks: never accounts, playback or anything
else.

## Add yours

1. Make your Look in Aurix.Studio, then save it: **Appearance → Looks → Save as a Look**.
2. On its card, tap **⋯ → Share → Send as text**, and copy the code (it starts with `AURIXLOOK1:`).
3. Add an entry to the end of `looks` in [`index.json`](index.json):

   ```json
   {
     "id": "your-look-name",
     "name": "Your Look's Name",
     "by": "your-github-name",
     "note": "What it is, in a few words",
     "code": "AURIXLOOK1:…"
   }
   ```

   - `id`: lowercase letters, digits and hyphens, up to 40 characters, not used by another Look.
   - `name`: up to 40 characters. `note`: up to 80.
4. Open a pull request. Each Look is looked at before it's added.

### A Look with its own photos

Codes leave out background photos. To include them, use **Share → Send as a file** with **Include its photos** on,
name the file `<id>.aurixlook`, add it to this folder, and add `"file": "<id>.aurixlook"` to your entry (keep the
`code` too: Aurix.Studio draws the Look's card from it). Files can be up to 8 MB. Only include photos you took or may share.
Fonts can't be added here.

### Checks

`ThemeGalleryTest` (in `app/src/test`) reads this folder: every entry needs a unique, valid id, a code that reads as a
Look holding only look settings, and its file when it names one. Run `./gradlew :app:testDebugUnitTest --tests
com.aurix.studio.ThemeGalleryTest` before opening the pull request.
