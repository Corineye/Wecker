# Schichtplan aus der Kalender-App

Der Wecker liest den Plan auf demselben Handy über den Anbieter `content://de.corin.kalender.schichten`, Methode
`lesen`. Die Antwort enthält unter `plan` einen JSON-Text:

```json
{"version": 1, "person": "Corin", "stand": 1798400000000,
 "tage": {"2027-01-04": "f"},
 "arten": [{"id": "f", "name": "Früh", "kurz": "F", "farbe": "#ff9f0a", "von": "06:00", "bis": "14:00"}]}
```

- Tage ohne Eintrag sind frei. Schichtarten ohne Uhrzeit sind zum Beispiel Urlaub.
- Die Kalender-App gibt den Plan nur an den Wecker mit dem richtigen Signaturschlüssel heraus. Wird der Schlüssel des
  Weckers gewechselt, muss der Fingerabdruck in der Kalender-App mitgeändert werden.
- Bei Änderungen schickt sie `de.corin.kalender.SCHICHTEN_GEAENDERT`. Die Nachricht enthält keine Daten, der Wecker holt
  sich den Plan danach selbst, außerdem bei jedem Start der App und nach einem Neustart.
- Der Wecker behält eine Kopie. Ein fehlender oder leerer Plan ersetzt sie nicht, damit ein Fehler im Kalender nicht dazu
  führt, dass es still bleibt.
- Liegt die Weckzeit nach dem Beginn der Schicht, klingelt es am Abend davor.
