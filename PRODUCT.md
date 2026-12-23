# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users
One owner (Gray) on his own Android phone, watching his own video files (camera clips, downloads, films, series, lectures) and occasional network streams/SMB shares. Usually one-handed, often at night.

## Product Purpose
Aether plays local and network video with two engines (Media3 and mpv) and makes a personal library quick to get back into. Opening the app is equally about resuming what was being watched and browsing folders for something new.

## Capabilities and Constraints
- Tabs: Home, Files, Player, Settings. The Web (spatial map) tab is removed.
- Files: folders, all videos, favorites, network (SMB); grid/list/big/tree layouts; sort, search, hide folders; multi-select (favorite, share, delete); long-press preview sheet.
- Player screens are designed separately (prototypes/player-mock.html, player/PlayerLook.kt); the rest of the app must sit beside that look.
- Settings: every existing option stays, regrouped. Named presets (looks) sit on top; fine sizes, gaps and strengths show only with "Show fine-tuning" on.
- One set of sizes: text 12/14/16/20 sp (`AetherText`), corners 8/12/20 dp (`Corners`), touch targets 48 dp (`TouchSize`), all in Theme.kt.
- Jetpack Compose + Material 3, Coil thumbnails. No network fonts at runtime; bundled Roboto Slab / Roboto Condensed are available.

## Brand Commitments
Name: Aether. Dark OLED ground. The player uses Roboto Slab bold titles and a red accent (#F87171); accent and highlight colours stay user-selectable.

## Evidence on Hand
The user's real library only; mocks use made-up file names and generated stills.

## Product Principles
- The video picture is the content; chrome stays quiet.
- Two taps to anything: resume, a folder, a setting.
- Every option the owner already tuned keeps working.

## Accessibility & Inclusion
48 dp touch targets, nothing under 12 sp, TalkBack labels on icon buttons.
