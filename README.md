# Aether

Aether is an Android video player for the files on your phone, SMB shares and network streams. It is written in Kotlin with Jetpack Compose and plays through two engines, Media3 and mpv.

**[Download the latest APK](https://github.com/Gray010/video-player/releases/latest)** (Android 10 or newer). Take `aether-N.apk` for any phone of the last years; `armeabi-v7a` is for old 32-bit phones and `x86_64` for emulators and Chromebooks. New versions install over the old one and keep your settings, and Aether tells you when there is one.

## Playback

- Media3 (ExoPlayer) handles common formats with little battery use. mpv (FFmpeg and libass) handles the rest.
- On Auto, Aether starts with Media3. It moves to mpv at the same position if the file fails, and to a lighter decoder if frames keep dropping. It remembers what worked for each file and file type.
- You can also pick the engine and the decoder yourself: Hardware, Hardware compatible or Software.
- Dragging to seek shows the frames under your finger. For 4K files stored on the phone, a second decoder keeps the frames before your position in memory so slow backward drags stay smooth.
- mpv can also remove colour banding and upscale with sharper filters.
- The ⋮ menu picks the sound track, makes quiet files up to three times as loud, and shifts the sound or the subtitles in steps of 0.1 s when they are out of sync. Shifting needs mpv, so Aether switches to it.
- Subtitles come from the video, from a file, or from [OpenSubtitles](https://www.opensubtitles.com) with your own free key. Their font, colour, size and height are up to you.
- With "Play in the background" on, the sound goes on when you leave the app, with controls on the lock screen.

## Gestures

| Gesture | Action |
|---|---|
| Swipe sideways | Seek |
| Swipe up or down on the left | Brightness |
| Swipe up or down on the right | Volume |
| Double-tap the left or right side | Skip back or forward |
| Double-tap the middle | Play or pause |
| Hold | Play faster |
| Pinch | Zoom |

All of these except the middle double-tap can be turned off in Settings.

## Library

- Home shows the video to resume, your folders ("Spaces") and recently added videos.
- Files lists folders, all videos, favorites and SMB shares as a grid, list, large thumbnails or a tree, with search and sorting.
- Swipe sideways to move between Home, Files and Player. Pull a list down at the top to bring it within reach of your thumb.
- Files named like `Show.S01E02.mkv` are grouped by series and season, and "Up next" follows the order of the episodes.
- "Find my NAS or computer" looks for shares on your Wi-Fi.
- On tablets and in landscape the tabs move to the side and lists use more columns.
- Long-press a video for a silent preview, and swipe up for its details and actions. Select several to favorite, share or delete them.
- The address bar in Files opens any level of a folder's path with one tap.
- Looks are ready-made designs for the whole app. Settings has the individual options behind them on seven pages with a live preview, and a search that finds every option.
- The app's colour comes from the last video you played, your wallpaper (Android 12 or newer), each video's own picture, or a fixed colour.

## Your data

- Everything stays on the phone. Aether goes online only for what you open, to look for a new version on GitHub once a day, and to OpenSubtitles when you search there. That search sends the title and a fingerprint of the file.
- Settings > About & backup saves settings, favorites and watch history to a file. Android's own backup covers the same. Neither contains passwords, so shares ask for theirs again on a new phone.
- Watch progress belongs to a file's name and folder. So it comes back with a backup, also on a new phone, and follows a file renamed or moved in Aether, but not one renamed in another app.

## Limits

- The smooth 4K backward drag doesn't cover network videos or Dolby Vision. HDR needs Android 12 or newer and a decoder that can convert it. Other videos use normal seeking.
- 4K `.ts` files have no list of keyframes, so fast drags can still lag.

## Build

You need JDK 17 or newer and the Android SDK.

```sh
./gradlew testDebugUnitTest assembleRelease
```

The APK is written to `app/build/outputs/apk/release/`.

The `play` build type leaves out "All files access" and the update check, which the Play Store doesn't accept: `./gradlew assemblePlay`.

`tools/device-check.sh app.apk` installs an APK on an emulator, plays a video in each engine and fails on a crash or a slow start. CI runs it before publishing. Run it, too, after an update of libmpv: mpv can drop options without an error, and Aether then says so in the player's engine menu, and the check fails.

Every push to `main` publishes a [release](https://github.com/Gray010/video-player/releases). Each `claude/` branch has its own `preview-…` pre-release, replaced with every push and removed with the branch. The release notes are the bullets added to [CHANGELOG.md](CHANGELOG.md) since the last release, and the app shows them before it updates, so add a line there with every change people will notice.

`tools/make-test-set.sh` generates short clips in many codecs, containers and subtitle formats with FFmpeg. Ready-made clips are in the [test set](https://github.com/Gray010/video-player/releases/tag/test-set).

## Licence

[GPL-3.0](LICENSE), because the app bundles mpv and FFmpeg through [libmpv-android](https://github.com/jarnedemeulemeester/libmpv-android). If you pass on an APK, pass on this source with it; the app links here from Settings > About & backup.
