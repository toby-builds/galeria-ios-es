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
adb shell content call --uri content://media --method scan_volume --arg external_primary >/dev/null 2>&1 || true
sleep 2
COUNT=$(adb shell content query --uri content://media/external/images/media --projection _id 2>/dev/null | grep -c '_id' || true)
if [ "$COUNT" -lt 10 ]; then
  for f in /tmp/photos/*.png; do
    adb shell content call --uri content://media --method scan_file --arg "/sdcard/Pictures/$(basename "$f")" >/dev/null 2>&1 || true
  done
  sleep 2
fi
echo "photos indexed: $(adb shell content query --uri content://media/external/images/media --projection _id 2>/dev/null | grep -c '_id' || true)"

adb install -r "$APK"
adb shell pm grant com.hubclub.iosgallery android.permission.READ_MEDIA_IMAGES || true
adb shell pm grant com.hubclub.iosgallery android.permission.READ_MEDIA_VIDEO || true
adb shell cmd uimode night no || true
adb shell settings put system screen_off_timeout 1800000 || true
sleep 2
adb shell am start -W -n com.hubclub.iosgallery/.MainActivity >/dev/null
sleep 12

# --- 1) the grid must keep its place when the viewer opens and closes --------
adb shell input swipe 160 520 160 140 600
sleep 1
adb shell input swipe 160 520 160 140 600
sleep 1
adb shell input swipe 160 520 160 140 600
sleep 3
adb exec-out screencap -p > screenshots/01-antes-del-visor.png
adb shell input tap 60 200
sleep 4
adb exec-out screencap -p > screenshots/02-visor.png
adb shell input keyevent 4
sleep 3
adb exec-out screencap -p > screenshots/03-despues-del-visor.png

# --- 2) selection and "Mover a privada" --------------------------------------
adb shell input swipe 60 200 60 200 900
sleep 2
adb exec-out screencap -p > screenshots/04-seleccion.png

# --- 3) the private folder asks for the phone's lock -------------------------
adb shell input keyevent 4
sleep 1
adb shell input tap 290 580
sleep 2
adb exec-out screencap -p > screenshots/05-menu.png
adb shell input tap 160 300
sleep 3
adb exec-out screencap -p > screenshots/06-puerta.png

# set a PIN and try the gate for real
adb shell locksettings set-pin 1234 || true
sleep 1
adb shell input tap 290 580
sleep 2
adb shell input tap 160 300
sleep 4
adb exec-out screencap -p > screenshots/07-puerta-con-pin.png
adb shell input text 1234
sleep 1
adb shell input keyevent 66
sleep 4
adb exec-out screencap -p > screenshots/08-carpeta-privada.png

# --- dark mode ---------------------------------------------------------------
adb shell cmd uimode night yes
sleep 5
adb exec-out screencap -p > screenshots/09-oscuro.png

ls -l screenshots
