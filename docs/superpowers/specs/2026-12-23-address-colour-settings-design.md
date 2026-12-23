# Address bar, resolution tag, one app colour, new Settings

Approved by Gray on 2026-12-23. Builds on `2026-12-22-aether-redesign-design.md`.

## Why

- The grey path bar can't be tapped, and the line above it skips folders that hold only folders (DCIM).
- Resolution is known but shown only with "Details: Full".
- The seekbar's white track runs under the coloured part, which leaves a pale rim on it.
- Settings is about 130 options in four long scrolls, with three separate colour pickers.

## What

1. **Address bar.** One bar replaces the path bar and the line above it. Every level is tappable. A level without videos
   of its own opens and shows its subfolders. A folder with both shows its subfolders as chips above its videos. Back
   (arrow and system) goes up one level.
2. **Resolution tag.** A small outlined tag after the details line wherever details are shown: `0:12 [4K]`.
   "Details: None" hides it.
3. **Seekbar.** The track starts where the coloured part ends.
4. **App colour.** One setting replaces Accent, Play button and highlights, Player accent and Accent from video:
   Last played video (default), Wallpaper (Android 12+), Each video's own, Fixed colour. Looks and player presets no
   longer change the colour.
   - The last video colour is saved, so the app opens in it. Streams and deleted videos leave it as it was.
   - Nothing played yet: wallpaper colour, then the fixed colour.
   - The player always takes the colour of the video on screen, except with Wallpaper and Fixed.
5. **Settings.** Front page: search, then Look & colour, Home, Files, Player look, Playback, Gestures & subtitles, Reset,
   each with its current values as the summary. A page keeps the pinned live preview and folds rarely used sliders under
   "Fine tuning". Search finds every option, folded or not, and it can be changed right in the results.

**Removed:** the options that restyled the Settings screen (Looks shown as, Pages shown as) and "Show storage path".
Every other option stays and keeps its saved value.

## Approaches considered for Settings

- **Front page, pages, search** (picked): short lists, two taps to anything, search for the rest.
- Keep the four sections and hide more: still long scrolls.
- Fewer options: breaks the rule that everything Gray tuned keeps working.

## Tasks

1. `browse/Breadcrumb.kt`: `foldersIn(path, folders)`, `folderAt(id, folders)`, every crumb has an id; `BrowseScreen` uses them. Tests.
2. `VideoCards.kt`: `resolution tag beside the details line; `SeekBar.kt`: track start.
3. `Settings.appColor`, `appColour(mode, fixed, wallpaper, video)`, `VideoAccent.kt`, `Theme.kt`, looks and presets. Tests.
4. `settings/Knobs.kt` as searchable rows, `SettingsScreen.kt` as front page, page and results. Tests: search matching, no
   setting left without a row.
5. README, PRODUCT.md, unit tests, release build.
