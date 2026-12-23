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
adb exec-out screencap -p > screenshots/01-biblioteca.png

# --- scroll, open the viewer, come back: the grid must stay put --------------
adb shell input swipe 160 450 160 150 300
sleep 1
adb shell input swipe 160 450 160 150 300
sleep 2
adb exec-out screencap -p > screenshots/02-antes-del-visor.png
adb shell input tap 60 200
sleep 4
adb exec-out screencap -p > screenshots/03-visor.png
adb shell input keyevent 4
sleep 3
adb exec-out screencap -p > screenshots/04-despues-del-visor.png

# --- albums, trash row -------------------------------------------------------
adb shell input tap 104 580
sleep 3
adb exec-out screencap -p > screenshots/05-albumes.png
adb shell input tap 160 128
sleep 3
adb exec-out screencap -p > screenshots/06-papelera.png
adb shell input keyevent 4
sleep 2

# --- open the folder, select, delete -----------------------------------------
adb shell input tap 85 300
sleep 3
adb exec-out screencap -p > screenshots/07-carpeta.png
adb shell input swipe 60 140 60 140 900
sleep 3
adb exec-out screencap -p > screenshots/08-seleccion.png
adb shell input tap 265 62
sleep 2
adb exec-out screencap -p > screenshots/09-todos.png
adb shell input tap 95 600
sleep 3
adb exec-out screencap -p > screenshots/10-confirmar.png
adb shell input tap 230 390
sleep 4
adb exec-out screencap -p > screenshots/11-tras-borrar.png

# --- trash must now hold the deleted items -----------------------------------
adb shell input keyevent 4
sleep 2
adb shell input tap 160 128
sleep 3
adb exec-out screencap -p > screenshots/12-papelera-con-elementos.png
adb shell input keyevent 4
sleep 2

# --- dark mode ---------------------------------------------------------------
adb shell cmd uimode night yes
sleep 6
adb exec-out screencap -p > screenshots/13-oscuro.png

ls -l screenshots
