#!/usr/bin/env bash
set -euo pipefail

APK=app/build/outputs/apk/release/app-release.apk
mkdir -p screenshots

# A few sample photos and a video, so the grid is not empty.
for c in red green blue orange purple teal; do
  ffmpeg -loglevel error -y -f lavfi -i color=c=$c:s=900x900 -frames:v 1 /tmp/$c.jpg
  adb push /tmp/$c.jpg /sdcard/Pictures/$c.jpg
done
ffmpeg -loglevel error -y -f lavfi -i color=c=navy:s=720x720 -t 2 /tmp/clip.mp4
adb push /tmp/clip.mp4 /sdcard/Movies/clip.mp4
adb shell cmd media_scanner scan /sdcard/Pictures || true
adb shell cmd media_scanner scan /sdcard/Movies || true
sleep 3

adb install -r "$APK"
adb shell pm grant com.hubclub.iosgallery android.permission.READ_MEDIA_IMAGES || true
adb shell pm grant com.hubclub.iosgallery android.permission.READ_MEDIA_VIDEO || true

adb shell cmd uimode night no || true
sleep 2
adb shell am start -W -n com.hubclub.iosgallery/.MainActivity
sleep 10
adb exec-out screencap -p > screenshots/01-claro.png

adb shell cmd uimode night yes
sleep 6
adb exec-out screencap -p > screenshots/02-oscuro.png

ls -l screenshots
