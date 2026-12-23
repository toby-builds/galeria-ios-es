#!/usr/bin/env bash
set -euo pipefail

APK=app/build/outputs/apk/release/app-release.apk
mkdir -p screenshots

# Texto visible en pantalla, para dejar constancia en el registro de lo que dice la app.
dump_text() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
  adb pull /sdcard/ui.xml /tmp/ui.txt >/dev/null 2>&1 || true
  sed -e 's/<[^>]*>/ /g' /tmp/ui.txt 2>/dev/null | tr -s ' \n' ' ' | head -c 600
}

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
for i in 1 2 3 4 5 6; do
  N=$(adb shell content query --uri content://media/external/images/media --projection _id 2>/dev/null | grep -c '_id' || true)
  echo "indexadas=$N"
  if [ "${N:-0}" -ge 46 ]; then break; fi
  adb shell content call --uri content://media --method scan_volume --arg external_primary >/dev/null 2>&1 || true
  sleep 5
done

adb install -r "$APK"
# "Todos los archivos" concedido por adb: es lo mismo que el interruptor de
# Ajustes. Se concede aqui para que el aviso de una sola vez no estorbe las
# pruebas; al final se revoca y se comprueba que el aviso sale.
adb shell appops set com.hubclub.iosgallery MANAGE_EXTERNAL_STORAGE allow || true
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

# --- 1b) el visor pasa de foto al deslizar ------------------------------------
adb shell input tap $((W/5)) $((H*3/10))
sleep 3
adb exec-out screencap -p > screenshots/03b-visor-foto-1.png
adb shell input swipe $((W*8/10)) $((H/2)) $((W*2/10)) $((H/2)) 250
sleep 3
adb exec-out screencap -p > screenshots/03c-visor-foto-2.png
if cmp -s screenshots/03b-visor-foto-1.png screenshots/03c-visor-foto-2.png; then
  echo "VISOR_PASA_AL_DESLIZAR=NO"
else
  echo "VISOR_PASA_AL_DESLIZAR=SI"
fi
adb shell input swipe $((W*8/10)) $((H/2)) $((W*2/10)) $((H/2)) 250
sleep 2
adb exec-out screencap -p > screenshots/03d-visor-foto-3.png
if cmp -s screenshots/03c-visor-foto-2.png screenshots/03d-visor-foto-3.png; then
  echo "VISOR_PASA_SEGUNDA_VEZ=NO"
else
  echo "VISOR_PASA_SEGUNDA_VEZ=SI"
fi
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

# --- pantallas inteligentes, con la biblioteca recien recargada ---------------
adb shell cmd uimode night no
sleep 2
adb shell am force-stop com.hubclub.iosgallery || true
sleep 1
adb shell am start -W -n com.hubclub.iosgallery/.MainActivity >/dev/null 2>&1 || true
sleep 10
MASF=$(python3 ci/tap_text.py "mas" || true); MASF=$(echo "$MASF" | head -1)
case "$MASF" in
  [0-9]*" "[0-9]*) adb shell input tap $MASF;;
  *) adb shell input tap $((W*93/100)) $((H-55));;
esac
sleep 3
BOR=$(python3 ci/tap_text.py "fotos borrosas" || true); BOR=$(echo "$BOR" | head -1)
echo "item_borrosas=$BOR"
case "$BOR" in
  [0-9]*" "[0-9]*) adb shell input tap $BOR;;
esac
sleep 30
adb exec-out screencap -p > screenshots/14-borrosas.png
echo "TEXTO_BORROSAS=$(dump_text)"
adb shell input keyevent 4
sleep 2
MASG=$(python3 ci/tap_text.py "mas" || true); MASG=$(echo "$MASG" | head -1)
case "$MASG" in
  [0-9]*" "[0-9]*) adb shell input tap $MASG;;
  *) adb shell input tap $((W*93/100)) $((H-55));;
esac
sleep 3
REP=$(python3 ci/tap_text.py "fotos repetidas" || true); REP=$(echo "$REP" | head -1)
echo "item_repetidas=$REP"
case "$REP" in
  [0-9]*" "[0-9]*) adb shell input tap $REP;;
esac
sleep 30
adb exec-out screencap -p > screenshots/15-repetidas.png
echo "TEXTO_REPETIDAS=$(dump_text)"
adb shell input keyevent 4
sleep 2
ALBT=$(python3 ci/tap_text.py "albumes" || true); ALBT=$(echo "$ALBT" | head -1)
case "$ALBT" in
  [0-9]*" "[0-9]*) adb shell input tap $ALBT;;
esac
sleep 4
adb exec-out screencap -p > screenshots/16-albumes.png
# pulsacion larga en un album: tiene que entrar en modo seleccion
HOYC=$(python3 ci/tap_text.py "hoy" || true); HOYC=$(echo "$HOYC" | head -1)
echo "album_hoy_largo=$HOYC"
case "$HOYC" in
  [0-9]*" "[0-9]*) HX=$(echo $HOYC|cut -d' ' -f1); HY=$(echo $HOYC|cut -d' ' -f2); adb shell input swipe $HX $HY $HX $HY 900;;
esac
sleep 3
adb exec-out screencap -p > screenshots/16b-album-seleccion.png
LISTO=$(python3 ci/tap_text.py "listo" || true); LISTO=$(echo "$LISTO" | head -1)
echo "album_entra_en_seleccion=$LISTO"
echo "TEXTO_ALBUMES=$(dump_text)"

# --- repetidas: seleccionar todas y borrar en bloque ------------------------
ANTES=$(adb shell content query --uri content://media/external/images/media --projection _id 2>/dev/null | grep -c '_id' || true)
echo "fotos_antes_de_borrar=$ANTES"
adb shell am force-stop com.hubclub.iosgallery || true
sleep 1
adb shell am start -W -n com.hubclub.iosgallery/.MainActivity >/dev/null 2>&1 || true
sleep 10
MASR=$(python3 ci/tap_text.py "mas" || true); MASR=$(echo "$MASR" | head -1)
case "$MASR" in [0-9]*" "[0-9]*) adb shell input tap $MASR;; *) adb shell input tap $((W*93/100)) $((H-55));; esac
sleep 3
REP2=$(python3 ci/tap_text.py "fotos repetidas" || true); REP2=$(echo "$REP2" | head -1)
echo "item_repetidas_2=$REP2"
case "$REP2" in [0-9]*" "[0-9]*) adb shell input tap $REP2;; esac
sleep 30
SEL=$(python3 ci/tap_text.py "seleccionar" || true); SEL=$(echo "$SEL" | head -1)
echo "boton_seleccionar=$SEL"
case "$SEL" in [0-9]*" "[0-9]*) adb shell input tap $SEL;; esac
sleep 3
TOD=$(python3 ci/tap_text.py "todas" || true); TOD=$(echo "$TOD" | head -1)
echo "boton_todas=$TOD"
case "$TOD" in [0-9]*" "[0-9]*) adb shell input tap $TOD;; esac
sleep 3
adb exec-out screencap -p > screenshots/17-repetidas-seleccionadas.png
echo "TEXTO_SELECCION=$(dump_text)"
BOR2=$(python3 ci/tap_text.py "borrar" || true); BOR2=$(echo "$BOR2" | head -1)
echo "boton_borrar=$BOR2"
case "$BOR2" in [0-9]*" "[0-9]*) adb shell input tap $BOR2;; esac
sleep 8
adb exec-out screencap -p > screenshots/18-repetidas-borradas.png
echo "TEXTO_BORRADAS=$(dump_text)"
DESPUES=$(adb shell content query --uri content://media/external/images/media --projection _id 2>/dev/null | grep -c '_id' || true)
echo "fotos_despues_de_borrar=$DESPUES"

# --- varios albumes a la vez: crear uno y borrarlo en bloque -----------------
adb shell am force-stop com.hubclub.iosgallery || true
sleep 1
adb shell appops set com.hubclub.iosgallery MANAGE_EXTERNAL_STORAGE allow || true
adb shell am start -W -n com.hubclub.iosgallery/.MainActivity >/dev/null 2>&1 || true
sleep 8
ALBT3=$(python3 ci/tap_text.py "albumes" || true); ALBT3=$(echo "$ALBT3" | head -1)
case "$ALBT3" in [0-9]*" "[0-9]*) adb shell input tap $ALBT3;; esac
sleep 3
NEW=$(python3 ci/tap_text.py "nuevo album" || true); NEW=$(echo "$NEW" | head -1)
echo "boton_nuevo_album=$NEW"
case "$NEW" in [0-9]*" "[0-9]*) adb shell input tap $NEW;; esac
sleep 2
adb shell input text "Prueba"
sleep 1
CRE=$(python3 ci/tap_text.py "crear" || true); CRE=$(echo "$CRE" | head -1)
case "$CRE" in [0-9]*" "[0-9]*) adb shell input tap $CRE;; esac
sleep 3
PUN=$(python3 ci/tap_text.py "prueba" || true); PUN=$(echo "$PUN" | head -1)
echo "album_prueba=$PUN"
case "$PUN" in [0-9]*" "[0-9]*) PX=$(echo $PUN|cut -d' ' -f1); PY2=$(echo $PUN|cut -d' ' -f2); adb shell input swipe $PX $PY2 $PX $PY2 900;; esac
sleep 2
adb exec-out screencap -p > screenshots/21-albumes-seleccion.png
BOR3=$(python3 ci/tap_text.py "borrar" || true); BOR3=$(echo "$BOR3" | head -1)
echo "boton_borrar_albumes=$BOR3"
case "$BOR3" in [0-9]*" "[0-9]*) adb shell input tap $BOR3;; esac
sleep 2
adb exec-out screencap -p > screenshots/22-albumes-confirmar.png
CONF=$(python3 ci/tap_text.py "eliminar album" || true); CONF=$(echo "$CONF" | head -1)
case "$CONF" in [0-9]*" "[0-9]*) adb shell input tap $CONF;; esac
sleep 3
adb exec-out screencap -p > screenshots/23-albumes-borrado.png
echo "TEXTO_ALBUMES_BORRADO=$(dump_text)"

# --- tres albumes propios: seleccionar los tres y borrarlos de una sola vez ---
adb shell am force-stop com.hubclub.iosgallery || true
sleep 1
adb shell am start -W -n com.hubclub.iosgallery/.MainActivity >/dev/null 2>&1 || true
sleep 8
ALBT4=$(python3 ci/tap_text.py "albumes" || true); ALBT4=$(echo "$ALBT4" | head -1)
case "$ALBT4" in [0-9]*" "[0-9]*) adb shell input tap $ALBT4;; esac
sleep 3
for n in 1 2 3; do
  NEW=$(python3 ci/tap_text.py "nuevo album" || true); NEW=$(echo "$NEW" | head -1)
  case "$NEW" in
    [0-9]*" "[0-9]*) ;;
    *) NEW="$((W*93/100)) $((H/12))";;
  esac
  echo "nuevo_album_$n=$NEW"
  adb shell input tap $NEW
  sleep 2
  adb shell input text "Prueba$n"
  sleep 1
  CRE=$(python3 ci/tap_text.py "crear" || true); CRE=$(echo "$CRE" | head -1)
  case "$CRE" in [0-9]*" "[0-9]*) adb shell input tap $CRE;; esac
  sleep 3
done
adb exec-out screencap -p > screenshots/24-tres-albumes.png
P1=$(python3 ci/tap_text.py "prueba1" || true); P1=$(echo "$P1" | head -1)
echo "album_1=$P1"
case "$P1" in
  [0-9]*" "[0-9]*) PX=$(echo $P1|cut -d' ' -f1); PY3=$(echo $P1|cut -d' ' -f2); adb shell input swipe $PX $PY3 $PX $PY3 900;;
esac
SELB=$(python3 ci/tap_text.py "seleccionar" || true); SELB=$(echo "$SELB" | head -1)
echo "boton_seleccionar_albumes=$SELB"
case "$SELB" in [0-9]*" "[0-9]*) adb shell input tap $SELB;; esac
sleep 2
TODB=$(python3 ci/tap_text.py "todas" || true); TODB=$(echo "$TODB" | head -1)
echo "boton_todas_albumes=$TODB"
case "$TODB" in [0-9]*" "[0-9]*) adb shell input tap $TODB;; esac
sleep 2
adb exec-out screencap -p > screenshots/25-tres-seleccionados.png
BORB=$(python3 ci/tap_text.py "borrar" || true); BORB=$(echo "$BORB" | head -1)
echo "boton_borrar_tres=$BORB"
case "$BORB" in [0-9]*" "[0-9]*) adb shell input tap $BORB;; esac
sleep 2
adb exec-out screencap -p > screenshots/26-aviso-tres.png
CONF3="$((W*66/100)) $((H*61/100))"
echo "confirmar_tres=$CONF3"
adb shell input tap $CONF3
sleep 4
adb exec-out screencap -p > screenshots/27-albumes-borrados.png

# --- ocultar un album que no es suyo y recuperarlo desde Personalizar --------
adb shell am force-stop com.hubclub.iosgallery || true
sleep 1
adb shell am start -W -n com.hubclub.iosgallery/.MainActivity >/dev/null 2>&1 || true
sleep 8
ALBT5=$(python3 ci/tap_text.py "albumes" || true); ALBT5=$(echo "$ALBT5" | head -1)
case "$ALBT5" in [0-9]*" "[0-9]*) adb shell input tap $ALBT5;; esac
sleep 3
HOY2=$(python3 ci/tap_text.py "hoy" || true); HOY2=$(echo "$HOY2" | head -1)
echo "album_a_ocultar=$HOY2"
case "$HOY2" in
  [0-9]*" "[0-9]*) HX2=$(echo $HOY2|cut -d' ' -f1); HY2=$(echo $HOY2|cut -d' ' -f2); adb shell input swipe $HX2 $HY2 $HX2 $HY2 900;;
esac
sleep 3
adb exec-out screencap -p > screenshots/28-ocultar-seleccion.png
OCU=$(python3 ci/tap_text.py "ocultar" || true); OCU=$(echo "$OCU" | head -1)
echo "boton_ocultar=$OCU"
case "$OCU" in [0-9]*" "[0-9]*) adb shell input tap $OCU;; esac
sleep 4
adb exec-out screencap -p > screenshots/29-lista-sin-el-album.png
# el menu vive en el dock de la pestana Fotos: primero Fotos, luego el ultimo boton del dock
adb shell input tap $((W*13/100)) $((H*92/100))
sleep 3
adb shell input tap $((W*87/100)) $((H*92/100))
sleep 3
adb exec-out screencap -p > screenshots/30a-menu-para-ajustes.png
PER=$(python3 ci/tap_text.py "personalizar" || true); PER=$(echo "$PER" | head -1)
echo "item_personalizar=$PER"
case "$PER" in [0-9]*" "[0-9]*) adb shell input tap $PER;; esac
sleep 3
adb exec-out screencap -p > screenshots/30b-personalizar-arriba.png
for i in 1 2 3 4 5 6; do
  adb shell input swipe $CX $YBOT $CX $YTOP 300; sleep 1
  adb exec-out screencap -p > screenshots/30c-personalizar-paso$i.png
done
sleep 2
adb exec-out screencap -p > screenshots/30-albumes-ocultos-ajustes.png

# --- album automatico que se queda vacio: NO debe decir "Album no disponible" -
adb shell am force-stop com.hubclub.iosgallery || true
sleep 1
adb shell am start -W -n com.hubclub.iosgallery/.MainActivity >/dev/null 2>&1 || true
sleep 10
ALBT2=$(python3 ci/tap_text.py "albumes" || true); ALBT2=$(echo "$ALBT2" | head -1)
case "$ALBT2" in [0-9]*" "[0-9]*) adb shell input tap $ALBT2;; esac
sleep 4
HOY=$(python3 ci/tap_text.py "hoy" || true); HOY=$(echo "$HOY" | head -1)
echo "album_hoy=$HOY"
case "$HOY" in [0-9]*" "[0-9]*) adb shell input tap $HOY;; esac
sleep 4
adb shell input swipe $((W/6)) $((H/4)) $((W/6)) $((H/4)) 900
sleep 2
TODO=$(python3 ci/tap_text.py "seleccionar todo" || true); TODO=$(echo "$TODO" | head -1)
echo "boton_seleccionar_todo=$TODO"
case "$TODO" in [0-9]*" "[0-9]*) adb shell input tap $TODO;; esac
sleep 2
PRIVM=$(python3 ci/tap_text.py "mover a privada" || true); PRIVM=$(echo "$PRIVM" | head -1)
echo "boton_mover_privada=$PRIVM"
case "$PRIVM" in [0-9]*" "[0-9]*) adb shell input tap $PRIVM;; esac
sleep 25
adb exec-out screencap -p > screenshots/19-album-vacio.png
echo "TEXTO_ALBUM_VACIO=$(dump_text)"

# --- el aviso del permiso sale una sola vez ---------------------------------
adb shell appops set com.hubclub.iosgallery MANAGE_EXTERNAL_STORAGE default || true
adb shell pm clear com.hubclub.iosgallery || true
sleep 1
adb shell pm grant com.hubclub.iosgallery android.permission.READ_MEDIA_IMAGES || true
adb shell pm grant com.hubclub.iosgallery android.permission.READ_MEDIA_VIDEO || true
adb shell am start -W -n com.hubclub.iosgallery/.MainActivity >/dev/null 2>&1 || true
sleep 10
adb exec-out screencap -p > screenshots/20-aviso-permiso.png
echo "TEXTO_AVISO=$(dump_text)"

ls -l screenshots
