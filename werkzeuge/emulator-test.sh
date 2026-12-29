#!/usr/bin/env bash
# Läuft auf GitHub in einem Android-Emulator, siehe .github/workflows/bauen.yml.
set -uo pipefail
mkdir -p ergebnis
fehler=0
APK=app/build/outputs/apk

# Der Emulator selbst startet manchmal gleich nach dem Hochfahren neu. Dann hier warten statt alles scheitern zu lassen.
for versuch in 1 2 3 4 5; do
  adb install -r -g $APK/debug/app-debug.apk && break
  echo "Emulator noch nicht bereit (Versuch $versuch)"
  sleep 20
  adb wait-for-device
  timeout 90 adb shell 'until service check package | grep -q ": found"; do sleep 2; done'
done
adb install -r -g $APK/androidTest/debug/app-debug-androidTest.apk
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0

adb shell settings put system time_12_24 24
adb shell dumpsys deviceidle whitelist +de.corineye.wecker.debug
adb logcat -c
# Hängt der Emulator, soll das den Lauf nicht bis zur Höchstdauer aufhalten.
timeout 1200 adb shell am instrument -w -r de.corineye.wecker.debug.test/androidx.test.runner.AndroidJUnitRunner | tee ergebnis/tests.txt
grep -q '^OK (' ergebnis/tests.txt || fehler=1
adb logcat -d > ergebnis/logcat-tests.txt
adb pull /data/local/tmp/bilder ergebnis/bilder || true
adb uninstall de.corineye.wecker.debug.test
adb uninstall de.corineye.wecker.debug

echo "== Verkleinerte Fassung: Wecker über Android-Schnittstelle stellen, PIN setzen, neu starten =="
PAKET=de.corineye.wecker
adb install -r -g ergebnis/wecker-test.apk
adb root >/dev/null; sleep 3; adb wait-for-device # Auf älteren Fassungen darf nur root fremde Wecker stellen.

stellen() { # Sekunden bis zum Wecker, Name
  SOLL=$(( $(adb shell date +%s) + $1 )); SOLL=$(( SOLL - SOLL % 60 ))
  adb shell input keyevent KEYCODE_WAKEUP
  adb shell am start -a android.intent.action.SET_ALARM -n $PAKET/.system.WeckerStellenActivity \
    --ei android.intent.extra.alarm.HOUR "$(adb shell date -d @$SOLL +%-H)" \
    --ei android.intent.extra.alarm.MINUTES "$(adb shell date -d @$SOLL +%-M)" \
    --es android.intent.extra.alarm.MESSAGE "$2" --ez android.intent.extra.alarm.SKIP_UI true
  sleep 3
}

# Schlechtester Fall ohne Ausnahme vom Akkusparen: Energiesparmodus, Tiefschlaf, App lange nicht benutzt.
akkutest() { # Name
  stellen 130 Akkutest
  adb shell input keyevent KEYCODE_HOME
  sleep 2
  adb shell dumpsys battery unplug
  adb shell dumpsys battery set level 9
  adb shell settings put global low_power 1
  adb shell am set-standby-bucket $PAKET restricted 2>/dev/null || adb shell am set-standby-bucket $PAKET rare
  adb shell input keyevent KEYCODE_SLEEP
  sleep 2
  adb shell am kill $PAKET
  adb shell dumpsys deviceidle force-idle
  echo "Sparmodus: $(adb shell settings get global low_power), Tiefschlaf: $(adb shell dumpsys deviceidle get deep), Prozess: $(adb shell pidof $PAKET || echo beendet)"
  klingelt=0
  while [ "$(adb shell date +%s)" -lt $(( SOLL + 30 )) ]; do
    if adb shell dumpsys activity services $PAKET | grep -q 'isForeground=true'; then klingelt=1; break; fi
    sleep 1
  done
  spaet=$(( $(adb shell date +%s) - SOLL ))
  if [ $klingelt = 1 ] && [ $spaet -ge 0 ] && [ $spaet -le 6 ]; then
    echo "OK: $1, klingelt nach $spaet s"
  else
    echo "FEHLER: $1, klingelt=$klingelt, Abweichung $spaet s"; fehler=1
  fi
  sleep 4
  adb shell dumpsys power | grep -m1 mWakefulness=
  adb shell screencap -p /data/local/tmp/akku.png && adb pull /data/local/tmp/akku.png "ergebnis/bilder/akku-$2.png"
  adb shell dumpsys deviceidle unforce
  adb shell settings put global low_power 0
  adb shell dumpsys battery reset
  adb shell pm clear $PAKET
  adb shell pm grant $PAKET android.permission.POST_NOTIFICATIONS 2>/dev/null
}

echo "== Update über die alte Fassung =="
# Die App wird danach nicht geöffnet: Android muss den Wecker trotzdem wieder kennen.
stellen 7200 Updatetest
adb shell input keyevent KEYCODE_HOME
adb install -r ergebnis/wecker-test.apk
sleep 8
adb shell dumpsys alarm | grep -q "$PAKET.KLINGELN" && echo "OK: nach dem Update angemeldet" || { echo "FEHLER: nach dem Update nicht angemeldet"; fehler=1; }
adb shell cat /data/user_de/0/$PAKET/files/wecker.json | grep -q Updatetest && echo "OK: Wecker nach dem Update noch da" || { echo "FEHLER: Wecker nach dem Update weg"; fehler=1; }
adb shell pm clear $PAKET
adb shell pm grant $PAKET android.permission.POST_NOTIFICATIONS 2>/dev/null

echo "== Akkusparen =="
akkutest "Energiesparmodus" 1
# „Akku: Eingeschränkt“ in den App-Einstellungen, das kommt Samsungs schlafenden Apps am nächsten.
adb shell cmd appops set $PAKET RUN_ANY_IN_BACKGROUND ignore
akkutest "Energiesparmodus und App eingeschränkt" 2
adb shell cmd appops set $PAKET RUN_ANY_IN_BACKGROUND allow

echo "== Neustart mit PIN =="
adb shell locksettings set-pin 1234
stellen 300 Neustarttest
adb shell dumpsys alarm > ergebnis/alarm-vorher.txt
grep -q "$PAKET.KLINGELN" ergebnis/alarm-vorher.txt && echo "OK: angemeldet" || { echo "FEHLER: nicht angemeldet"; fehler=1; }
# Android schreibt erst nach etwa 10 Sekunden auf die Platte, dass die App benutzt wurde.
sleep 20
adb reboot
adb wait-for-device
until [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]; do sleep 2; done
sleep 20
adb shell dumpsys alarm > ergebnis/alarm-nachher.txt
grep -q "$PAKET.KLINGELN" ergebnis/alarm-nachher.txt && echo "OK: nach Neustart wieder angemeldet, Handy noch gesperrt" || { echo "FEHLER: nach Neustart weg"; fehler=1; }
adb shell dumpsys user | grep -E 'State:' | head -2
klingelt=0
for _ in $(seq 1 150); do
  if adb shell dumpsys activity services $PAKET | grep -q 'isForeground=true'; then klingelt=1; break; fi
  sleep 2
done
echo "Soll $(adb shell date -d @$SOLL +%T), jetzt $(adb shell date +%T)"
[ $klingelt = 1 ] && echo "OK: klingelt vor dem ersten Entsperren" || { echo "FEHLER: klingelt nicht"; fehler=1; }
sleep 5
adb shell screencap -p /data/local/tmp/neustart.png && adb pull /data/local/tmp/neustart.png ergebnis/bilder/neustart.png
adb shell dumpsys audio | grep -iE 'USAGE_ALARM' | head -5
adb logcat -d > ergebnis/logcat-neustart.txt
grep -A15 'FATAL EXCEPTION' ergebnis/logcat-*.txt | head -60
grep -iE 'wecker' ergebnis/logcat-neustart.txt | grep -vE 'dex2oat|artd' | head -40
echo "Fehler: $fehler"
exit $fehler
