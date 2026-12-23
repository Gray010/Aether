#!/usr/bin/env bash
# Installs an APK on the connected emulator, plays a video through both engines and measures cold starts.
# Usage: tools/device-check.sh app.apk   (needs adb and ffmpeg; results land in device-check/)
set -euo pipefail
apk="$1"; app=com.gray.player.debug; out=device-check
limit=3000 # ms, median cold start; an emulator without a graphics card is several times slower than a phone
mkdir -p "$out"

ffmpeg -hide_banner -loglevel error -y -f lavfi -i testsrc2=size=1280x720:rate=30:duration=30 -f lavfi -i sine=duration=30 \
  -c:v libx264 -preset ultrafast -pix_fmt yuv420p -c:a aac "$out/clip.mp4"
# MPEG-4 part 2 with AC-3 in AVI: Android has no decoder for it, so this one ends up in mpv.
ffmpeg -hide_banner -loglevel error -y -f lavfi -i testsrc2=size=640x360:rate=25:duration=30 -f lavfi -i sine=duration=30 \
  -c:v msmpeg4 -c:a ac3 "$out/old.avi"

adb install -r -g "$apk"
adb shell mkdir -p /sdcard/Movies
adb push "$out/clip.mp4" "$out/old.avi" /sdcard/Movies/
adb shell content call --uri content://media --method scan_volume --arg external_primary
adb logcat -c

alive() { # what
  if [ -z "$(adb shell pidof "$app")" ] || adb logcat -d | grep -q "FATAL EXCEPTION\|Fatal signal.*gray"; then
    adb logcat -d > "$out/logcat.txt"; echo "Crashed: $1"; grep -A15 "FATAL EXCEPTION\|Fatal signal" "$out/logcat.txt" || true; exit 1
  fi
  adb exec-out screencap -p > "$out/$1.png"
}

times=()
for _ in 1 2 3 4 5; do
  adb shell am force-stop "$app"; sleep 1
  times+=("$(adb shell am start -W -n "$app/com.gray.player.MainActivity" | tr -d '\r' | sed -n 's/^TotalTime: //p')")
  sleep 2
done
alive home

for f in clip.mp4 old.avi; do
  id=$(adb shell content query --uri content://media/external/video/media --projection _id --where "\"_display_name='$f'\"" | tr -d '\r' | sed -n 's/.*_id=\([0-9]*\).*/\1/p')
  adb shell am start -W -a android.intent.action.VIEW -t video/* -d "content://media/external/video/media/$id" --grant-read-uri-permission -n "$app/com.gray.player.player.PlayerActivity"
  sleep 8
  alive "play-${f%.*}"
  adb shell input keyevent BACK; sleep 1
done

if adb logcat -d -s mpv | grep "Refused option"; then echo "This libmpv no longer knows these options"; exit 1; fi

median=$(printf '%s\n' "${times[@]}" | sort -n | sed -n 3p)
echo "Cold starts: ${times[*]} ms, median $median ms (limit $limit)" | tee -a "$out/startup.txt" "${GITHUB_STEP_SUMMARY:-/dev/null}"
[ "$median" -le "$limit" ]
