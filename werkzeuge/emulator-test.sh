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
adb logcat -c
adb shell am instrument -w -r de.corineye.wecker.debug.test/androidx.test.runner.AndroidJUnitRunner | tee ergebnis/tests.txt
grep -q '^OK (' ergebnis/tests.txt || fehler=1
adb logcat -d > ergebnis/logcat-tests.txt
adb pull /data/local/tmp/bilder ergebnis/bilder || true
adb uninstall de.corineye.wecker.debug.test
adb uninstall de.corineye.wecker.debug

echo "== Verkleinerte Fassung: Wecker über Android-Schnittstelle stellen, PIN setzen, neu starten =="
PAKET=de.corineye.wecker
adb install -r -g ergebnis/wecker-test.apk
adb root >/dev/null; sleep 3; adb wait-for-device # Auf älteren Fassungen darf nur root fremde Wecker stellen.
adb shell locksettings set-pin 1234
SOLL=$(( $(adb shell date +%s) + 270 ))
H=$(adb shell date -d @$SOLL +%-H); M=$(adb shell date -d @$SOLL +%-M)
adb shell input keyevent KEYCODE_WAKEUP
adb shell am start -a android.intent.action.SET_ALARM -n $PAKET/.system.WeckerStellenActivity \
  --ei android.intent.extra.alarm.HOUR "$H" --ei android.intent.extra.alarm.MINUTES "$M" \
  --es android.intent.extra.alarm.MESSAGE Neustarttest --ez android.intent.extra.alarm.SKIP_UI true
sleep 3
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
