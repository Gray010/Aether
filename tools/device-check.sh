#!/usr/bin/env bash
# Installs an APK on the connected emulator, uses its main features by tapping through them, and measures cold starts.
# Usage: tools/device-check.sh app.apk   (needs adb, ffmpeg and python3; screenshots land in device-check/)
set -uo pipefail
apk="$1"; app=com.gray.player.debug; out=device-check
limit=3000 # ms, median cold start; an emulator without a graphics card is several times slower than a phone
mkdir -p "$out"
failed=0

shot() { adb exec-out screencap -p > "$out/$1.png"; }
say() { echo "::notice title=$1::$2"; }
bad() {
  shot "failed-${1// /-}"
  echo "::error title=$1::$2. Playback: $(state). On the screen: $(grep -o ' \(text\|content-desc\)="[^"]\+"' "$out/ui.xml" 2> /dev/null | cut -d'"' -f2 | head -25 | tr '\n' '|')"
  failed=$((failed + 1))
  if [ $failed -ge 4 ]; then adb logcat -d > "$out/logcat.txt"; echo "Enough failures"; exit 1; fi
}
# Only for still screens: uiautomator gives up on one that keeps changing, such as a playing video.
dump() { adb shell rm -f /sdcard/ui.xml; timeout 15 adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb exec-out cat /sdcard/ui.xml > "$out/ui.xml" 2> /dev/null; }
# Prints the middle of the first element whose text or description is $1, or else contains it.
find_ui() {
  python3 - "$out/ui.xml" "$1" <<'P'
import re, sys, html
found = []
for m in re.finditer(r'<node [^>]*>', open(sys.argv[1], encoding='utf-8', errors='replace').read()):
    get = lambda k: html.unescape((re.search(' ' + k + r'="([^"]*)"', m[0]) or [0, ''])[1])
    said = [get('text'), get('content-desc')]
    x1, y1, x2, y2 = map(int, re.findall(r'\d+', get('bounds')))
    want = sys.argv[2].lower() # some Android versions write buttons in capitals
    said = [t.lower() for t in said]
    if any(want in t for t in said) and x2 > x1 and y2 > y1:
        found.append((want not in said, len(found), (x1 + x2) // 2, (y1 + y2) // 2))
if found: print(*min(found)[2:])
P
}
sees() { for _ in 1 2 3; do dump; [ -n "$(find_ui "$1")" ] && return 0; sleep 1; done; return 1; }
# Width and height as the screen is held now.
size() { adb shell dumpsys window displays | grep -m1 -o 'cur=[0-9]*x[0-9]*' | tr -c '0-9' ' '; }
# In the player's menu, which lies on the right and scrolls when the screen is low.
in_menu() {
  for _ in 1 2 3; do
    dump; [ -n "$(find_ui "$1")" ] && break
    set -- "$1" $(size)
    adb shell input swipe $(($2 * 80 / 100)) $(($3 * 80 / 100)) $(($2 * 80 / 100)) $(($3 * 35 / 100)) 400; sleep 1
  done
  tap "$1"
}
expect() { if sees "$2"; then echo "ok: $1"; else bad "$1" "Didn't find \"$2\" on the screen"; fi; }
tap() { if sees "$1"; then adb shell input tap $(find_ui "$1"); sleep 1; else bad "tap $1" "Didn't find \"$1\" on the screen"; fi; }
hold() { if sees "$1"; then p=$(find_ui "$1"); adb shell input swipe $p $p 900; sleep 1; else bad "hold $1" "Didn't find \"$1\" on the screen"; fi; }
start() { adb shell am start -W -n "$app/com.gray.player.MainActivity" | tr -d '\r' | sed -n 's/^TotalTime: //p'; }
fresh() { adb shell am force-stop "$app"; sleep 1; start > /dev/null; sleep 2; }
state() { adb shell dumpsys media_session | grep -A14 "Aether" | grep -m1 -o "state=PlaybackState {state=[A-Z0-9()]*" | sed 's/.*state=//'; }

clip() { # name, codecs...
  local name="$1"; shift
  ffmpeg -hide_banner -loglevel error -y -f lavfi -i testsrc2=size=640x360:rate=25:duration=90 -f lavfi -i sine=440:duration=90 -f lavfi -i sine=880:duration=90 -i "$out/subs.srt" \
    -map 0 -map 1 -map 2 "$@" "$out/$name" && adb push "$out/$name" "/sdcard/Movies/$name" > /dev/null
}
printf '1\n00:00:00,100 --> 00:01:29,000\nHello there\n' > "$out/subs.srt"
h264=(-map 3 -c:v libx264 -preset ultrafast -pix_fmt yuv420p -c:a aac -c:s srt -metadata:s:a:0 language=eng -metadata:s:a:1 title=Commentary)
adb shell mkdir -p /sdcard/Movies/.Secret
clip The.Show.S01E01.mkv "${h264[@]}"
clip The.Show.S01E02.mkv "${h264[@]}"
# MPEG-4 v3 with AC-3 in AVI: Android has no decoder for it, so this one ends up in mpv.
clip old.avi -c:v msmpeg4 -c:a ac3
adb push "$out/The.Show.S01E01.mkv" /sdcard/Movies/.Secret/Hidden.mkv > /dev/null
adb shell content call --uri content://media --method scan_volume --arg external_primary > /dev/null

# --- Access: refused twice, Android stops asking; the app must then lead to Android's settings and notice the change.
adb install -r "$apk" || exit 1
adb logcat -c
start > /dev/null; sleep 2
for _ in 1 2; do
  sleep 1; dump; p=$(find_ui "t allow"); [ -n "$p" ] && adb shell input tap $p; sleep 2; dump
  [ -n "$(find_ui "Open settings")" ] && break
  adb shell input tap $(find_ui "Allow"); sleep 2
done
shot access
expect "refused access" "Open settings"
tap "Open settings"; sleep 2
adb shell pm grant "$app" android.permission.READ_MEDIA_VIDEO
adb shell input keyevent BACK; sleep 2
adb shell pidof "$app" > /dev/null || start > /dev/null
expect "access noticed on return" "Recently added"
shot home

# --- Cold start
times=()
for _ in 1 2 3 4 5; do adb shell am force-stop "$app"; sleep 1; times+=("$(start)"); sleep 2; done
median=$(printf '%s\n' "${times[@]}" | sort -n | sed -n 3p)
say "Cold start" "${times[*]} ms, median $median ms (limit $limit)"
[ "$median" -le "$limit" ] || bad "Cold start" "median $median ms"

# --- The Player tab plays the last video by itself, and a short look leaves no trace
tap Player; sleep 5
s=$(state); case "$s" in *PLAYING*|3) echo "ok: Player tab plays";; *) bad "Player tab" "didn't start by itself: $s";; esac
fresh; dump; [ -n "$(find_ui "Continue")" ] && bad "Player tab" "opening it put a video under Continue watching"

# --- Long-press on Home, series, episode names
hold "S1 E"; sleep 2; shot preview
[ "$(adb shell dumpsys window windows | grep -c "Window #.*$app")" -gt 1 ] && echo "ok: menu on Home" || bad "menu on Home" "a long press opened nothing"
adb shell input keyevent BACK; sleep 1
tap Files; tap Series; tap "The Show"; expect "seasons" "Season 1"; shot series

# --- Player: guide once, tracks, boost, sync (which moves to mpv), subtitles
tap "S1 E1"; sleep 2; expect "gesture guide" "Got it"; shot guide; tap "Got it"; sleep 2
# An empty reading says nothing about the controls, and a tap on visible controls would hide them.
pause_shown() {
  adb shell input keyevent MEDIA_PAUSE; sleep 1
  for _ in 1 2 3 4 5; do
    dump
    [ -n "$(find_ui More)" ] && return
    [ -s "$out/ui.xml" ] && { set -- $(size); adb shell input tap $(($1 / 2)) $(($2 / 2)); }
    sleep 1
  done
}
pause_shown; shot player
tap More; in_menu Sound; expect "sound tracks" "Commentary"; tap Commentary
tap More; in_menu Sound; in_menu "200%"; in_menu "0.1 s later"; sleep 3
expect "sound sync" "Sound sync: 0.1 s later"; shot sync
adb shell input keyevent BACK; sleep 1
s=$(state); case "$s" in *PLAYING*|3) bad "sync" "a paused video started playing";; esac
fresh; tap Files; tap Series; tap "The Show"; tap "S1 E2"; sleep 3; pause_shown
tap More; in_menu Subtitles; expect "online subtitles" "Find online"; shot subtitles

# --- Background play
fresh; tap Files; tap Series; tap "The Show"; tap "S1 E1"; sleep 3; pause_shown; tap More; in_menu "Play in the background"
adb shell input keyevent BACK; adb shell input keyevent BACK; sleep 1
fresh; tap Files; tap Series; tap "The Show"; tap "S1 E1"; sleep 5
adb shell input keyevent HOME; sleep 4
adb shell dumpsys activity services "$app" | grep -q "isForeground=true" && echo "ok: background service" || bad "Background play" "no foreground service"
s=$(state); case "$s" in *PLAYING*|3) echo "ok: plays on";; *) bad "Background play" "state is $s";; esac
adb shell input keyevent MEDIA_PAUSE; sleep 1
s=$(state); case "$s" in *PAUSED*|2) echo "ok: pauses from outside";; *) bad "Background play" "the pause button left it at $s";; esac
start > /dev/null; sleep 2; shot back
adb shell dumpsys activity services "$app" | grep -q "isForeground=true" && bad "Background play" "the service stays after coming back"

# --- Hidden videos
adb shell appops set "$app" MANAGE_EXTERNAL_STORAGE allow
adb root > /dev/null; sleep 2; adb wait-for-device # to switch the scan on without hunting for its row
adb shell am force-stop "$app"
adb shell "sed -i 's#</map>#<boolean name=\"scan_hidden\" value=\"true\" /></map>#' /data/data/$app/shared_prefs/settings.xml"
fresh; tap Files; expect "hidden folder" ".Secret"; shot hidden
tap Settings; shot settings

# --- mpv
id=$(adb shell content query --uri content://media/external/video/media --projection _id --where "\"_display_name='old.avi'\"" | tr -d '\r' | sed -n 's/.*_id=\([0-9]*\).*/\1/p')
adb shell am start -W -a android.intent.action.VIEW -t 'video/*' -d "content://media/external/video/media/$id" --grant-read-uri-permission -n "$app/com.gray.player.player.PlayerActivity" > /dev/null
sleep 8; shot mpv
s=$(state); case "$s" in *PLAYING*|3) echo "ok: mpv plays";; *) bad "mpv" "state is $s";; esac
adb shell input keyevent BACK; sleep 1

# --- A tablet lying down
adb shell wm size 1600x1000; adb shell wm density 213; fresh; shot wide; tap Files; shot wide-files; adb shell wm size reset; adb shell wm density reset

adb logcat -d > "$out/logcat.txt"
if grep -q "FATAL EXCEPTION\|Fatal signal.*gray\|ANR in $app" "$out/logcat.txt"; then
  bad "Crash" "$(grep -A8 "FATAL EXCEPTION\|Fatal signal.*gray\|ANR in $app" "$out/logcat.txt" | cut -c32-200 | head -9 | tr '\n' '~' | sed 's/~/%0A/g')"
fi
r=$(grep "Refused option" "$out/logcat.txt" | sed 's/.*Refused option //' | sort -u | tr '\n' ' ')
[ -n "$r" ] && bad "mpv options" "This libmpv no longer knows: $r"
[ $failed -eq 0 ]
