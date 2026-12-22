# Aether

Aether is an Android video player for your own files and streams, built with Kotlin and Jetpack Compose.

- **Two engines:** Media3 (ExoPlayer) for light, hardware playback, and mpv (FFmpeg + libass) for everything else.
  **Auto** starts on Media3 and moves to mpv at the same position if Media3 can't play the file.
- **Decoders:** Hardware, Hardware compatible, Software. Pick the engine and decoder from the chip at the top of the player.
- **Gallery browser:** folders, all videos and favorites; list, grid and big-thumbnail layouts; quality, duration,
  new and watched badges with resume bars; sort, instant search, hidden folders; long-press for a silent preview with a scrub bar.
- **Gestures:** swipe left side for brightness, right side for volume, sideways to seek, double-tap the sides to skip 10 s,
  pinch to zoom, hold for 2× speed.

## Install

Download the APK from the [latest build](../../releases/tag/latest) and open it on the phone (Android 10 or newer, 64-bit ARM).
Each new build installs over the previous one.

## Build

`./gradlew assembleRelease` (JDK 17+, Android SDK). CI builds every push.

## Licence

GPL-3.0, because the app bundles mpv and FFmpeg through [libmpv-android](https://github.com/jarnedemeulemeester/libmpv-android).
