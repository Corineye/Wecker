# Wecker

Ein Android-Wecker, den man nicht im Halbschlaf ausschaltet: Er verstummt erst, wenn du einen bestimmten
Strichcode (z. B. die ISBN eines Buchs), QR-Code oder NFC-Tag scannst.

- Echter Wecker über Androids `AlarmManager.setAlarmClock`: pünktlich im Tiefschlaf, ohne Internet, auch nach einem
  Neustart und vor dem ersten Entsperren.
- Gedrückt halten macht ihn stumm und öffnet gleich den Scanner. Beim Loslassen klingelt er sofort weiter.
  Schlummern gibt es nur bei Weckern ohne Code und ohne Aufgabe.
- Zum Ausschalten auf Wunsch zusätzlich eine Aufgabe: rechnen, Reihenfolge merken, Satz abtippen, schütteln, ein paar
  Schritte gehen, eine Kugel balancieren oder Licht anmachen.
- Fragt auf Wunsch ein paar Minuten später nach, ob du wirklich wach bist. Ohne Antwort klingelt es wieder.
- Kategorien wie Arbeit oder Sport schalten alle ihre Wecker zusammen ein und aus.
- Schichtwecker: Weckzeit je Schichtart, still an freien Tagen. Der Plan kommt auf dem Handy direkt aus einer
  Kalender-App ([docs/schichtplan.md](docs/schichtplan.md)).
- Widget mit dem nächsten Wecker, der sich dort einmal auslassen lässt.
- Andere Apps und Assistenten können Wecker stellen (`ACTION_SET_ALARM`).
- Folgt Dark Mode, Farben, Schriftgröße und 12/24-Stunden-Anzeige des Handys.
- Keine Werbung, kein Konto. Die App hat nicht einmal die Berechtigung, ins Internet zu gehen. Von Codes wird nur ein
  gesalzener Prüfwert gespeichert.

Ab Android 8. Bauen und Signieren: [docs/bauen.md](docs/bauen.md). Geplante Home-Assistant-Anbindung:
[docs/ha-anbindung.md](docs/ha-anbindung.md).

Die Schrift der Uhrzeiten ist Barlow (SIL Open Font License, siehe `lizenzen/`). Die Wecktöne sind selbst erzeugt
(`werkzeuge/toene.py`).
