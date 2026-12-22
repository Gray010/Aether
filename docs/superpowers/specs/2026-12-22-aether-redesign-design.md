# Aether redesign: approved design

Approved on 2026-12-22 from an interactive mock. Each part is its own commit, so any of them can be undone alone.

1. **Resume card.** Title 16 sp by default with a size slider (12–24 sp), equal Resume / Start over halves, darker lower gradient.
2. **Long-press sheet.** Shows the video (seekbar on it), name, and one row: Details, Play centred, Delete. It swipes up to a list and always snaps:
   closed, open, or at the end of Details. The list holds Start over / Favorite / Watched in one row, then Share, Save this frame,
   Rename, Move to folder, Select. Details expands in place. The Player tab gets an info button with the same details.
3. **Accent from video.** Off by default. Only the resume card, the sheet and the player take the video's colour; it is lifted until dark
   text on it is readable.
4. **Layout strip and scope chips.** Icons, with the chosen one expanding to show its name; four equal scope chips.
5. **Settings.** Four sections (Look, Home, Files, Player) and one pinned preview that follows the last touched row; it moves to the left in
   landscape. Every option stays.
6. **Tab bar and swiping.** "Split" floating pill (default) with Settings in its own round button. Home, Files and Player swipe; Settings
   opens only by tap. Pill, Bar and Icons only stay available.
7. **Pull-down.** Pulling at the top of a list opens a large centred title area that stays until you scroll up. It lives in `CollapsingHeader`.

Limits: Android only lets apps move videos into DCIM, Movies and Pictures. Network videos have no details.
