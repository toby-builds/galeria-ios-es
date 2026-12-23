#!/usr/bin/env bash
set -euo pipefail

APK=app/build/outputs/apk/release/app-release.apk
mkdir -p screenshots

# --- sample photos -----------------------------------------------------------
mkdir -p /tmp/photos
python3 ci/make_images.py /tmp/photos
adb shell mkdir -p /sdcard/Pictures /sdcard/DCIM/Camera || true
for f in /tmp/photos/*.png; do
  adb push "$f" /sdcard/Pictures/ >/dev/null || adb push "$f" /sdcard/DCIM/Camera/ >/dev/null || true
done

# MediaStore: scan the volume, then fall back to per-file scans
adb shell content call --uri content://media --method scan_volume --arg external_primary >/dev/null 2>&1 || true
sleep 2
COUNT=$(adb shell content query --uri content://media/external/images/media --projection _id 2>/dev/null | grep -c '_id' || true)
if [ "$COUNT" -lt 3 ]; then
  for f in /tmp/photos/*.png; do
    adb shell content call --uri content://media --method scan_file --arg "/sdcard/Pictures/$(basename "$f")" >/dev/null 2>&1 || true
    adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file:///sdcard/Pictures/$(basename "$f")" >/dev/null 2>&1 || true
  done
  sleep 2
  COUNT=$(adb shell content query --uri content://media/external/images/media --projection _id 2>/dev/null | grep -c '_id' || true)
fi
echo "photos indexed: $COUNT"

# --- install and open --------------------------------------------------------
adb install -r "$APK"
adb shell pm grant com.hubclub.iosgallery android.permission.READ_MEDIA_IMAGES || true
adb shell pm grant com.hubclub.iosgallery android.permission.READ_MEDIA_VIDEO || true
adb shell cmd uimode night no || true
sleep 2
adb shell am start -W -n com.hubclub.iosgallery/.MainActivity >/dev/null
sleep 12
adb exec-out screencap -p > screenshots/01-biblioteca-claro.png

# --- albums screen -----------------------------------------------------------
adb shell input tap 104 580
sleep 4
adb exec-out screencap -p > screenshots/02-albumes.png

# open the first album card (top-left of the grid)
adb shell input tap 85 330
sleep 4
adb exec-out screencap -p > screenshots/03-carpeta.png

# long press the first thumbnail -> selection mode
adb shell input swipe 60 300 60 300 900
sleep 3
adb exec-out screencap -p > screenshots/04-seleccion.png

# select all (top right)
adb shell input tap 265 62
sleep 3
adb exec-out screencap -p > screenshots/05-todos.png

# delete (bottom left)
adb shell input tap 95 600
sleep 3
adb exec-out screencap -p > screenshots/06-confirmar.png

echo "done"
