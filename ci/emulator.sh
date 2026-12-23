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

# --- screen geometry: every tap below is a fraction of the real screen ---------
adb shell wm size
SZ=$(adb shell wm size | sed -n 's/.*: \([0-9]\+\)x\([0-9]\+\)$/\1 \2/p' | tail -1)
W=$(echo "$SZ" | cut -d' ' -f1); H=$(echo "$SZ" | cut -d' ' -f2)
[ -n "${W:-}" ] && [ -n "${H:-}" ] || { W=1080; H=1920; }
CX=$((W/2)); LX=$((W/5)); RX=$((W*9/10))
YTOP=$((H/3)); YBOT=$((H*3/4)); YBAR=$((H-90))
echo "screen ${W}x${H}"

# --- 1) the grid must keep its place when the viewer opens and closes --------
adb exec-out screencap -p > screenshots/00-inicio.png
# scroll up with gestures that really cover the screen (4 swipes)
for i in 1 2 3 4; do
  adb shell input swipe $CX $YBOT $CX $YTOP 350
  sleep 1
done
sleep 2
adb exec-out screencap -p > screenshots/01-antes-del-visor.png
md5sum screenshots/00-inicio.png screenshots/01-antes-del-visor.png
if cmp -s screenshots/00-inicio.png screenshots/01-antes-del-visor.png; then
  echo "SCROLL_GESTURE=NO_MOVIO_LA_REJILLA"
else
  echo "SCROLL_GESTURE=OK_LA_REJILLA_SE_MOVIO"
fi
adb shell input tap $((W/5)) $((H*3/10))
sleep 1
adb exec-out screencap -p > screenshots/02a-visor-con-barra.png
sleep 5
adb exec-out screencap -p > screenshots/02b-visor-sin-barra.png
adb shell input tap $CX $((H/2))
sleep 1
adb exec-out screencap -p > screenshots/02c-visor-barra-vuelve.png
adb logcat -d -s GALLERY_TAP:I | tail -5
adb shell input tap $((W/2)) $((H-140))
sleep 2
adb exec-out screencap -p > screenshots/02e-visor-toque-en-el-borde.png
adb logcat -d -s GALLERY_TAP:I | tail -5
adb shell input tap $CX $((H/2))
sleep 5
adb exec-out screencap -p > screenshots/02d-visor-sin-barra-otra-vez.png
if cmp -s screenshots/02b-visor-sin-barra.png screenshots/02c-visor-barra-vuelve.png; then
  echo "BARRA_VUELVE_AL_TOCAR=NO"
else
  echo "BARRA_VUELVE_AL_TOCAR=SI"
fi
if cmp -s screenshots/02a-visor-con-barra.png screenshots/02b-visor-sin-barra.png; then
  echo "BARRA_SE_ESCONDE_SOLA=NO"
else
  echo "BARRA_SE_ESCONDE_SOLA=SI"
fi
adb shell input keyevent 4
sleep 3
adb exec-out screencap -p > screenshots/03-despues-del-visor.png
if cmp -s screenshots/01-antes-del-visor.png screenshots/03-despues-del-visor.png; then
  echo "REJILLA_TRAS_VISOR=IGUAL_AL_SALIR"
else
  echo "REJILLA_TRAS_VISOR=CAMBIO_AL_SALIR"
fi

# --- 1b) la pantalla de fotos borrosas ----------------------------------------
MASB=$(python3 ci/tap_text.py "mas" || true); MASB=$(echo "$MASB" | head -1)
echo "boton_mas_borrosas=$MASB"
case "$MASB" in
  [0-9]*" "[0-9]*) adb shell input tap $MASB;;
  *) adb shell input tap $((W*93/100)) $((H-55));;
esac
sleep 3
BOR=$(python3 ci/tap_text.py "fotos borrosas" || true); BOR=$(echo "$BOR" | head -1)
echo "item_borrosas=$BOR"
case "$BOR" in
  [0-9]*" "[0-9]*) adb shell input tap $BOR;;
esac
sleep 25
adb exec-out screencap -p > screenshots/03b-borrosas.png
adb shell input keyevent 4
sleep 2

# --- 1c) álbumes automáticos por fecha ----------------------------------------
ALBTAB=$(python3 ci/tap_text.py "albumes" || true); ALBTAB=$(echo "$ALBTAB" | head -1)
echo "tab_albumes=$ALBTAB"
case "$ALBTAB" in
  [0-9]*" "[0-9]*) adb shell input tap $ALBTAB;;
esac
sleep 4
adb exec-out screencap -p > screenshots/03c-albumes.png

# --- 1d) fotos repetidas ------------------------------------------------------
FOTTAB=$(python3 ci/tap_text.py "biblioteca" || true); FOTTAB=$(echo "$FOTTAB" | head -1)
echo "tab_fotos=$FOTTAB"
case "$FOTTAB" in
  [0-9]*" "[0-9]*) adb shell input tap $FOTTAB;;
esac
sleep 3
MASR=$(python3 ci/tap_text.py "mas" || true); MASR=$(echo "$MASR" | head -1)
case "$MASR" in
  [0-9]*" "[0-9]*) adb shell input tap $MASR;;
  *) adb shell input tap $((W*93/100)) $((H-55));;
esac
sleep 3
REP=$(python3 ci/tap_text.py "fotos repetidas" || true); REP=$(echo "$REP" | head -1)
echo "item_repetidas=$REP"
case "$REP" in
  [0-9]*" "[0-9]*) adb shell input tap $REP;;
esac
sleep 25
adb exec-out screencap -p > screenshots/03d-repetidas.png
adb shell input keyevent 4
sleep 2

# --- 2) selection, "A privada" y la carpeta privada ---------------------------
adb shell input swipe $((W/5)) $((H*3/10)) $((W/5)) $((H*3/10)) 900
sleep 2
adb exec-out screencap -p > screenshots/04-seleccion.png
MOV=$(python3 ci/tap_text.py "a privada" || true); MOV=$(echo "$MOV" | head -1)
echo "accion_a_privada=$MOV"
case "$MOV" in
  [0-9]*" "[0-9]*) adb shell input tap $MOV; sleep 4;;
esac
adb exec-out screencap -p > screenshots/04b-movida-a-privada.png
adb shell input keyevent 4
sleep 1

# --- 3) la carpeta privada pide el bloqueo del telefono ----------------------
adb shell locksettings set-pin 1234 || true
sleep 1
adb shell input keyevent 4
sleep 1
MAS=$(python3 ci/tap_text.py "mas" || true); MAS=$(echo "$MAS" | head -1)
echo "boton_mas=$MAS"
case "$MAS" in
  [0-9]*" "[0-9]*) adb shell input tap $MAS;;
  *) adb shell input tap $((W*93/100)) $((H-55));;
esac
sleep 3
adb exec-out screencap -p > screenshots/05-menu.png
PRIV=$(python3 ci/tap_text.py "carpeta privada" || true); PRIV=$(echo "$PRIV" | head -1)
echo "item_privada=$PRIV"
case "$PRIV" in
  [0-9]*" "[0-9]*) adb shell input tap $PRIV;;
esac
sleep 4
adb exec-out screencap -p > screenshots/06-puerta.png
for k in 8 9 10 11; do adb shell input keyevent $k; sleep 0.4; done
sleep 1
adb shell input keyevent 66 || true
sleep 4
adb exec-out screencap -p > screenshots/07-carpeta-privada.png
adb shell input keyevent 4
sleep 2
adb exec-out screencap -p > screenshots/08-vuelta-a-fotos.png

# --- dark mode ---------------------------------------------------------------
adb shell cmd uimode night yes
sleep 3
adb shell am start -W -n com.hubclub.iosgallery/.MainActivity >/dev/null 2>&1 || true
sleep 8
adb exec-out screencap -p > screenshots/09-oscuro.png
adb shell input tap $((W/5)) $((H*3/10))
sleep 1
adb exec-out screencap -p > screenshots/10-visor-oscuro-con-barra.png
sleep 5
adb exec-out screencap -p > screenshots/11-visor-oscuro-sin-barra.png
adb shell input tap $CX $((H/2))
sleep 1
adb exec-out screencap -p > screenshots/12-visor-oscuro-barra-vuelve.png
adb shell input keyevent 4
sleep 2
adb exec-out screencap -p > screenshots/13-oscuro-tras-visor.png

ls -l screenshots
