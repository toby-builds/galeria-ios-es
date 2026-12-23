#!/usr/bin/env bash
set -euo pipefail

APK=app/build/outputs/apk/release/app-release.apk
mkdir -p screenshots

# A few sample photos, so the grid is not empty. Generated with the standard
# library: the runner has no ffmpeg.
mkdir -p /tmp/photos
python3 ci/make_images.py /tmp/photos

adb shell mkdir -p /sdcard/Pictures || true
adb shell mkdir -p /sdcard/DCIM || true
for f in /tmp/photos/*.png; do
  adb push "$f" /sdcard/Pictures/ || adb push "$f" /sdcard/DCIM/ || true
done
for f in /tmp/photos/*.png; do
  adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file:///sdcard/Pictures/$(basename "$f")" >/dev/null || true
done
adb shell cmd media_scanner scan /sdcard/Pictures || true
adb shell cmd media_scanner scan /sdcard/DCIM || true
sleep 3
adb shell ls /sdcard/Pictures /sdcard/DCIM || true

adb install -r "$APK"
adb shell pm grant com.hubclub.iosgallery android.permission.READ_MEDIA_IMAGES || true
adb shell pm grant com.hubclub.iosgallery android.permission.READ_MEDIA_VIDEO || true

adb shell cmd uimode night no || true
sleep 2
adb shell am start -W -n com.hubclub.iosgallery/.MainActivity
sleep 12
adb exec-out screencap -p > screenshots/01-claro.png

adb shell cmd uimode night yes
sleep 8
adb exec-out screencap -p > screenshots/02-oscuro.png

ls -l screenshots
