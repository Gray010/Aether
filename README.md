# Aether

Aether is an Android video player for the files on your phone, SMB shares and network streams. It is written in Kotlin with Jetpack Compose and plays through two engines, Media3 and mpv.

**[Download the latest APK](https://github.com/Gray010/video-player/releases/latest)** (Android 10 or newer, 64-bit ARM). Open it on the phone to install. New versions install over the old one and keep your settings.

## Playback

- Media3 (ExoPlayer) handles common formats with little battery use. mpv (FFmpeg and libass) handles the rest.
- On Auto, Aether starts with Media3. It moves to mpv at the same position if the file fails, and to a lighter decoder if frames keep dropping. It remembers what worked for each file and file type.
- You can also pick the engine and the decoder yourself: Hardware, Hardware compatible or Software.
- Dragging to seek shows the frames under your finger. For 4K files stored on the phone, a second decoder keeps the frames before your position in memory so slow backward drags stay smooth.
- mpv can also remove colour banding, upscale with sharper filters and shift subtitle timing.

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
- Long-press a video for a silent preview, and swipe up for its details and actions. Select several to favorite, share or delete them.
- The address bar in Files opens any level of a folder's path with one tap.
- Looks are ready-made designs for the whole app. Settings has the individual options behind them on six pages with a live preview, and a search that finds every option.
- The app's colour comes from the last video you played, your wallpaper (Android 12 or newer), each video's own picture, or a fixed colour.

## Limits

- The smooth 4K backward drag doesn't cover network videos or Dolby Vision. HDR needs Android 12 or newer and a decoder that can convert it. Other videos use normal seeking.
- 4K `.ts` files have no list of keyframes, so fast drags can still lag.

## Build

You need JDK 17 or newer and the Android SDK.

```sh
./gradlew testDebugUnitTest assembleRelease
```

The APK is written to `app/build/outputs/apk/release/`.

Every push to `main` publishes a [release](https://github.com/Gray010/video-player/releases). Pushes to `claude/` branches replace the `preview` pre-release.

`tools/make-test-set.sh` generates short clips in many codecs, containers and subtitle formats with FFmpeg. Ready-made clips are in the [test set](https://github.com/Gray010/video-player/releases/tag/test-set).

## Licence

[GPL-3.0](LICENSE), because the app bundles mpv and FFmpeg through [libmpv-android](https://github.com/jarnedemeulemeester/libmpv-android).
